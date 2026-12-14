#include <alsa/asoundlib.h>
#include <string.h>

#include "atl_mixer.h"

#define PCM_DEVICE "default"
#define OUT_RATE 48000
#define PERIOD_US 10000
#define BUFFER_US 40000 // play() to sound: at most this plus the sound server's latency
/* opening the stream costs 70 to 100 ms with PulseAudio's ALSA plugin, so it
 * stays open (drained, nothing written) for a while after the last sound */
#define IDLE_CLOSE_US (30 * G_USEC_PER_SEC)
#define MAX_PERIOD_FRAMES 4096

struct _ATLMixerStream {
	gatomicrefcount ref;
	ATLSound *sound;
	guint64 pos; // frames in 32.32 fixed point
	float left, right;
	float rate;
	int loop;
	gboolean paused;
	gboolean finished;
	ATLMixerEndedFunc ended_func;
	gpointer ended_data;
};

static struct {
	GMutex lock;
	GCond cond;
	GPtrArray *streams; // playing or paused, one reference each
	gboolean running;   // the thread exists
	gboolean test_mode;
	int out_rate;
} mixer;

static ATLMixerStream *stream_ref(ATLMixerStream *stream)
{
	g_atomic_ref_count_inc(&stream->ref);
	return stream;
}

void atl_mixer_stream_unref(ATLMixerStream *stream)
{
	if (stream && g_atomic_ref_count_dec(&stream->ref)) {
		atl_sound_unref(stream->sound);
		g_free(stream);
	}
}

static gboolean has_playing_locked(void)
{
	for (guint i = 0; mixer.streams && i < mixer.streams->len; i++) {
		ATLMixerStream *stream = g_ptr_array_index(mixer.streams, i);
		if (!stream->paused)
			return TRUE;
	}
	return FALSE;
}

/* adds one stream's frames to acc; returns FALSE when it reached its end */
static gboolean mix_stream(ATLMixerStream *stream, int32_t *acc, int frames)
{
	const ATLSound *sound = stream->sound;
	const int16_t *data = sound->data;
	const guint64 total = sound->frames;
	const guint64 step = (guint64)((double)stream->rate * sound->rate / mixer.out_rate * 4294967296.0);
	const int32_t gain_l = (int32_t)(stream->left * 32768.f);
	const int32_t gain_r = (int32_t)(stream->right * 32768.f);

	for (int i = 0; i < frames; i++) {
		guint64 index = stream->pos >> 32;
		while (index >= total) {
			if (stream->loop == 0)
				return FALSE;
			if (stream->loop > 0)
				stream->loop--;
			stream->pos -= total << 32;
			index = stream->pos >> 32;
		}
		guint64 next = index + 1 < total ? index + 1 : (stream->loop != 0 ? 0 : index);
		int32_t frac = (int32_t)((stream->pos & 0xffffffff) >> 17); // 15 bits
		int32_t l, r;
		if (sound->channels == 1) {
			int32_t a = data[index], b = data[next];
			l = r = a + (((b - a) * frac) >> 15);
		} else {
			int32_t a = data[2 * index], b = data[2 * next];
			l = a + (((b - a) * frac) >> 15);
			a = data[2 * index + 1], b = data[2 * next + 1];
			r = a + (((b - a) * frac) >> 15);
		}
		acc[2 * i] += (l * gain_l) >> 15;
		acc[2 * i + 1] += (r * gain_r) >> 15;
		stream->pos += step;
	}
	return TRUE;
}

/* mixes one period into out (stereo); moves streams that ended to ended */
static void render_locked(int16_t *out, int frames, GPtrArray *ended)
{
	int32_t acc[MAX_PERIOD_FRAMES * 2];

	memset(acc, 0, frames * 2 * sizeof(int32_t));
	for (guint i = 0; mixer.streams && i < mixer.streams->len;) {
		ATLMixerStream *stream = g_ptr_array_index(mixer.streams, i);
		if (!stream->paused && !mix_stream(stream, acc, frames)) {
			stream->finished = TRUE;
			g_ptr_array_add(ended, g_ptr_array_steal_index(mixer.streams, i));
			continue;
		}
		i++;
	}
	for (int i = 0; i < frames * 2; i++)
		out[i] = CLAMP(acc[i], G_MININT16, G_MAXINT16);
}

static gboolean deliver_ended(gpointer user_data)
{
	ATLMixerStream *stream = user_data;
	ATLMixerEndedFunc func;
	gpointer data;

	g_mutex_lock(&mixer.lock);
	func = stream->finished ? stream->ended_func : NULL;
	data = stream->ended_data;
	g_mutex_unlock(&mixer.lock);
	if (func)
		func(stream, data);
	return G_SOURCE_REMOVE;
}

static void dispatch_ended(GPtrArray *ended)
{
	for (guint i = 0; i < ended->len; i++) {
		ATLMixerStream *stream = g_ptr_array_index(ended, i);
		if (stream->ended_func) // read without the lock: a stale value only costs an idle call
			g_idle_add_full(G_PRIORITY_DEFAULT, deliver_ended, stream_ref(stream), (GDestroyNotify)atl_mixer_stream_unref);
	}
	g_ptr_array_set_size(ended, 0);
}

static snd_pcm_t *open_pcm(snd_pcm_uframes_t *period_frames)
{
	snd_pcm_t *pcm;
	snd_pcm_hw_params_t *hw;
	snd_pcm_sw_params_t *sw;
	unsigned int rate = OUT_RATE;
	unsigned int buffer_time = BUFFER_US;
	unsigned int period_time = PERIOD_US;
	int ret;

	ret = snd_pcm_open(&pcm, PCM_DEVICE, SND_PCM_STREAM_PLAYBACK, 0);
	if (ret < 0) {
		g_warning("atl_mixer: cannot open \"%s\": %s; sounds stay silent", PCM_DEVICE, snd_strerror(ret));
		return NULL;
	}
	snd_pcm_hw_params_alloca(&hw);
	snd_pcm_hw_params_any(pcm, hw);
	if ((ret = snd_pcm_hw_params_set_access(pcm, hw, SND_PCM_ACCESS_RW_INTERLEAVED)) < 0 ||
	    (ret = snd_pcm_hw_params_set_format(pcm, hw, SND_PCM_FORMAT_S16)) < 0 ||
	    (ret = snd_pcm_hw_params_set_channels(pcm, hw, 2)) < 0 ||
	    (ret = snd_pcm_hw_params_set_rate_near(pcm, hw, &rate, NULL)) < 0)
		goto fail;
	snd_pcm_hw_params_set_buffer_time_near(pcm, hw, &buffer_time, NULL);
	snd_pcm_hw_params_set_period_time_near(pcm, hw, &period_time, NULL);
	if ((ret = snd_pcm_hw_params(pcm, hw)) < 0)
		goto fail;
	snd_pcm_hw_params_get_period_size(hw, period_frames, NULL);
	*period_frames = CLAMP(*period_frames, 64, MAX_PERIOD_FRAMES);
	mixer.out_rate = rate;

	snd_pcm_sw_params_alloca(&sw);
	snd_pcm_sw_params_current(pcm, sw);
	snd_pcm_sw_params_set_start_threshold(pcm, sw, *period_frames); // start with the first period: low latency
	snd_pcm_sw_params_set_avail_min(pcm, sw, *period_frames);
	snd_pcm_sw_params(pcm, sw);
	return pcm;

fail:
	g_warning("atl_mixer: cannot set up \"%s\": %s; sounds stay silent", PCM_DEVICE, snd_strerror(ret));
	snd_pcm_close(pcm);
	return NULL;
}

static snd_pcm_t *write_period(snd_pcm_t *pcm, const int16_t *buffer, snd_pcm_uframes_t frames)
{
	if (!pcm) {
		g_usleep((gulong)frames * G_USEC_PER_SEC / mixer.out_rate);
		return NULL;
	}
	while (frames > 0) {
		snd_pcm_sframes_t written = snd_pcm_writei(pcm, buffer, frames);
		if (written < 0)
			written = snd_pcm_recover(pcm, written, 1) < 0 ? written : 0;
		if (written < 0) {
			g_warning("atl_mixer: cannot write: %s; sounds stay silent", snd_strerror(written));
			snd_pcm_close(pcm);
			return NULL;
		}
		buffer += written * 2;
		frames -= written;
	}
	return pcm;
}

static gpointer mixer_thread(gpointer data)
{
	snd_pcm_uframes_t period = PERIOD_US * OUT_RATE / G_USEC_PER_SEC;
	snd_pcm_t *pcm = open_pcm(&period);
	g_autoptr(GPtrArray) ended = g_ptr_array_new_with_free_func((GDestroyNotify)atl_mixer_stream_unref);
	int16_t *buffer = g_new(int16_t, MAX_PERIOD_FRAMES * 2);

	g_mutex_lock(&mixer.lock);
	while (TRUE) {
		if (!has_playing_locked()) {
			g_mutex_unlock(&mixer.lock);
			if (pcm) {
				snd_pcm_drain(pcm);
				snd_pcm_prepare(pcm);
			}
			g_mutex_lock(&mixer.lock);
			gint64 end = g_get_monotonic_time() + IDLE_CLOSE_US;
			while (!has_playing_locked())
				if (!g_cond_wait_until(&mixer.cond, &mixer.lock, end))
					break;
			if (!has_playing_locked())
				break;
		}
		render_locked(buffer, period, ended);
		g_mutex_unlock(&mixer.lock);
		dispatch_ended(ended);
		pcm = write_period(pcm, buffer, period);
		g_mutex_lock(&mixer.lock);
	}
	mixer.running = FALSE;
	g_mutex_unlock(&mixer.lock);
	if (pcm)
		snd_pcm_close(pcm);
	g_free(buffer);
	return NULL;
}

static void wake_locked(void)
{
	if (mixer.test_mode)
		return;
	if (!mixer.running) {
		mixer.running = TRUE;
		g_thread_unref(g_thread_new("atl-mixer", mixer_thread, NULL));
	} else {
		g_cond_signal(&mixer.cond);
	}
}

void atl_mixer_prepare(void)
{
	g_mutex_lock(&mixer.lock);
	if (!mixer.out_rate)
		mixer.out_rate = OUT_RATE;
	wake_locked();
	g_mutex_unlock(&mixer.lock);
}

ATLMixerStream *atl_mixer_stream_new(ATLSound *sound, float left, float right, int loop, float rate, gboolean paused)
{
	ATLMixerStream *stream = g_new0(ATLMixerStream, 1);

	g_atomic_ref_count_init(&stream->ref);
	stream->sound = atl_sound_ref(sound);
	stream->left = left;
	stream->right = right;
	stream->loop = loop;
	stream->rate = rate;
	stream->paused = paused;

	g_mutex_lock(&mixer.lock);
	if (!mixer.streams)
		mixer.streams = g_ptr_array_new();
	if (!mixer.out_rate)
		mixer.out_rate = OUT_RATE;
	g_ptr_array_add(mixer.streams, stream_ref(stream));
	if (!paused)
		wake_locked();
	g_mutex_unlock(&mixer.lock);
	return stream;
}

void atl_mixer_stream_set_ended_func(ATLMixerStream *stream, ATLMixerEndedFunc func, gpointer user_data)
{
	g_mutex_lock(&mixer.lock);
	stream->ended_func = func;
	stream->ended_data = user_data;
	g_mutex_unlock(&mixer.lock);
}

void atl_mixer_stream_pause(ATLMixerStream *stream)
{
	g_mutex_lock(&mixer.lock);
	stream->paused = TRUE;
	g_mutex_unlock(&mixer.lock);
}

void atl_mixer_stream_resume(ATLMixerStream *stream)
{
	g_mutex_lock(&mixer.lock);
	if (!stream->finished && stream->paused) {
		stream->paused = FALSE;
		wake_locked();
	}
	g_mutex_unlock(&mixer.lock);
}

void atl_mixer_stream_stop(ATLMixerStream *stream)
{
	gboolean removed = FALSE;

	g_mutex_lock(&mixer.lock);
	if (!stream->finished) {
		stream->finished = TRUE;
		removed = g_ptr_array_remove(mixer.streams, stream);
	}
	g_mutex_unlock(&mixer.lock);
	if (removed)
		atl_mixer_stream_unref(stream);
}

void atl_mixer_stream_set_volume(ATLMixerStream *stream, float left, float right)
{
	g_mutex_lock(&mixer.lock);
	stream->left = left;
	stream->right = right;
	g_mutex_unlock(&mixer.lock);
}

void atl_mixer_stream_set_rate(ATLMixerStream *stream, float rate)
{
	g_mutex_lock(&mixer.lock);
	stream->rate = rate;
	g_mutex_unlock(&mixer.lock);
}

void atl_mixer_stream_set_loop(ATLMixerStream *stream, int loop)
{
	g_mutex_lock(&mixer.lock);
	stream->loop = loop;
	g_mutex_unlock(&mixer.lock);
}

gboolean atl_mixer_stream_is_active(ATLMixerStream *stream)
{
	g_mutex_lock(&mixer.lock);
	gboolean active = !stream->finished;
	g_mutex_unlock(&mixer.lock);
	return active;
}

gboolean atl_mixer_stream_is_playing(ATLMixerStream *stream)
{
	g_mutex_lock(&mixer.lock);
	gboolean playing = !stream->finished && !stream->paused;
	g_mutex_unlock(&mixer.lock);
	return playing;
}

gint64 atl_mixer_stream_get_position_ms(ATLMixerStream *stream)
{
	g_mutex_lock(&mixer.lock);
	gint64 frame = MIN((gint64)(stream->pos >> 32), stream->sound->frames);
	g_mutex_unlock(&mixer.lock);
	return frame * 1000 / stream->sound->rate;
}

void atl_mixer_stream_set_position_ms(ATLMixerStream *stream, gint64 msec)
{
	g_mutex_lock(&mixer.lock);
	gint64 frame = CLAMP(msec * stream->sound->rate / 1000, 0, stream->sound->frames);
	stream->pos = (guint64)frame << 32;
	g_mutex_unlock(&mixer.lock);
}

void atl_mixer_set_test_mode(int out_rate)
{
	g_mutex_lock(&mixer.lock);
	mixer.test_mode = TRUE;
	mixer.out_rate = out_rate;
	g_mutex_unlock(&mixer.lock);
}

void atl_mixer_render(int16_t *out, int frames)
{
	g_autoptr(GPtrArray) ended = g_ptr_array_new_with_free_func((GDestroyNotify)atl_mixer_stream_unref);

	while (frames > 0) {
		int n = MIN(frames, MAX_PERIOD_FRAMES);
		g_mutex_lock(&mixer.lock);
		render_locked(out, n, ended);
		g_mutex_unlock(&mixer.lock);
		dispatch_ended(ended);
		out += n * 2;
		frames -= n;
	}
}
