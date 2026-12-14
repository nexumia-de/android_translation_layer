/* The SoundPool decoder (atl_sound) and mixer (atl_mixer) without ALSA or Java. */
#include <fcntl.h>
#include <glib.h>
#include <glib/gstdio.h>
#include <string.h>
#include <unistd.h>

#include "../../src/api-impl-jni/audio/atl_mixer.h"
#include "../../src/api-impl-jni/audio/atl_sound.h"

static void put_le(GByteArray *b, guint32 v, int bytes)
{
	for (int i = 0; i < bytes; i++) {
		guint8 c = (v >> (8 * i)) & 0xff;
		g_byte_array_append(b, &c, 1);
	}
}

/* a 16-bit PCM WAV file; sample i of channel c is value(i, c) */
static GByteArray *make_wav(int rate, int channels, int frames, int16_t (*value)(int i, int c))
{
	GByteArray *b = g_byte_array_new();
	int data_size = frames * channels * 2;

	g_byte_array_append(b, (const guint8 *)"RIFF", 4);
	put_le(b, 36 + data_size, 4);
	g_byte_array_append(b, (const guint8 *)"WAVEfmt ", 8);
	put_le(b, 16, 4);
	put_le(b, 1, 2); // PCM
	put_le(b, channels, 2);
	put_le(b, rate, 4);
	put_le(b, rate * channels * 2, 4);
	put_le(b, channels * 2, 2);
	put_le(b, 16, 2);
	g_byte_array_append(b, (const guint8 *)"data", 4);
	put_le(b, data_size, 4);
	for (int i = 0; i < frames; i++)
		for (int c = 0; c < channels; c++)
			put_le(b, (guint16)value(i, c), 2);
	return b;
}

static char *write_temp(GByteArray *b)
{
	char *path = NULL;
	int fd = g_file_open_tmp("atl-sound-test-XXXXXX", &path, NULL);
	g_assert_cmpint(fd, >=, 0);
	g_assert_cmpint(write(fd, b->data, b->len), ==, b->len);
	close(fd);
	return path;
}

static int16_t ramp(int i, int c) { return (int16_t)((i % 1000) * 10 + c); }
static int16_t constant(int i, int c) { return 1000; }
static int16_t loud(int i, int c) { return 30000; }

static ATLSound *decode_wav(int rate, int channels, int frames, int16_t (*value)(int i, int c), gint64 max_bytes, gint64 max_ms)
{
	GByteArray *b = make_wav(rate, channels, frames, value);
	char *path = write_temp(b);
	ATLSound *sound = atl_sound_decode_path(path, max_bytes, max_ms);
	g_unlink(path);
	g_free(path);
	g_byte_array_unref(b);
	return sound;
}

static void test_decode_mono(void)
{
	ATLSound *sound = decode_wav(22050, 1, 11025, ramp, 0, 0);
	g_assert_nonnull(sound);
	g_assert_cmpint(sound->channels, ==, 1);
	g_assert_cmpint(sound->rate, ==, 22050);
	g_assert_cmpint(sound->frames, ==, 11025);
	for (int i = 0; i < sound->frames; i++)
		g_assert_cmpint(sound->data[i], ==, ramp(i, 0));
	g_assert_cmpint(atl_sound_duration_ms(sound), ==, 500);
	atl_sound_unref(sound);
}

static void test_decode_stereo_keeps_channels(void)
{
	ATLSound *sound = decode_wav(44100, 2, 4410, ramp, 0, 0);
	g_assert_nonnull(sound);
	g_assert_cmpint(sound->channels, ==, 2);
	g_assert_cmpint(sound->rate, ==, 44100);
	g_assert_cmpint(sound->data[2 * 7], ==, ramp(7, 0));
	g_assert_cmpint(sound->data[2 * 7 + 1], ==, ramp(7, 1));
	atl_sound_unref(sound);
}

static void test_decode_high_rate_resampled(void)
{
	ATLSound *sound = decode_wav(96000, 2, 96000, constant, 0, 0);
	g_assert_nonnull(sound);
	g_assert_cmpint(sound->rate, ==, 48000);
	g_assert_cmpint(sound->frames, >=, 47900);
	g_assert_cmpint(sound->frames, <=, 48100);
	atl_sound_unref(sound);
}

static void test_decode_truncates(void)
{
	ATLSound *sound = decode_wav(22050, 1, 11025, ramp, 1000, 0);
	g_assert_nonnull(sound);
	g_assert_cmpint(sound->frames, ==, 500);
	atl_sound_unref(sound);
}

static void test_decode_too_long(void)
{
	g_assert_null(decode_wav(22050, 1, 11025, ramp, 0, 100));
	ATLSound *sound = decode_wav(22050, 1, 11025, ramp, 0, 1000);
	g_assert_nonnull(sound);
	atl_sound_unref(sound);
}

static void test_decode_garbage(void)
{
	GByteArray *b = g_byte_array_new();
	for (int i = 0; i < 4096; i++) {
		guint8 c = g_random_int();
		g_byte_array_append(b, &c, 1);
	}
	char *path = write_temp(b);
	g_assert_null(atl_sound_decode_path(path, 0, 0));
	g_unlink(path);
	g_free(path);
	g_byte_array_unref(b);
	g_assert_null(atl_sound_decode_path("/nonexistent/file.ogg", 0, 0));
}

/* an asset in an APK: offset and length within a bigger file; the fd's position stays */
static void test_decode_fd_range(void)
{
	GByteArray *wav = make_wav(22050, 1, 2205, ramp);
	GByteArray *b = g_byte_array_new();
	g_byte_array_append(b, (const guint8 *)"PK-junk-before-the-entry", 24);
	g_byte_array_append(b, wav->data, wav->len);
	g_byte_array_append(b, (const guint8 *)"junk after", 10);
	char *path = write_temp(b);
	int fd = open(path, O_RDONLY);
	lseek(fd, 3, SEEK_SET);

	ATLSound *sound = atl_sound_decode_fd(fd, 24, wav->len, 0, 0);
	g_assert_nonnull(sound);
	g_assert_cmpint(sound->frames, ==, 2205);
	g_assert_cmpint(sound->data[100], ==, ramp(100, 0));
	g_assert_cmpint(lseek(fd, 0, SEEK_CUR), ==, 3);
	atl_sound_unref(sound);

	close(fd);
	g_unlink(path);
	g_free(path);
	g_byte_array_unref(b);
	g_byte_array_unref(wav);
}

static int ended_calls;
static void on_ended(ATLMixerStream *stream, gpointer data)
{
	ended_calls++;
}

static void drain_main_context(void)
{
	while (g_main_context_iteration(NULL, FALSE))
		;
}

static void test_mix_volume_and_end(void)
{
	ATLSound *sound = decode_wav(22050, 1, 100, constant, 0, 0);
	int16_t out[2 * 200];

	ATLMixerStream *stream = atl_mixer_stream_new(sound, 1.f, 0.5f, 0, 1.f, FALSE);
	atl_mixer_stream_set_ended_func(stream, on_ended, NULL);
	ended_calls = 0;
	atl_mixer_render(out, 200);
	g_assert_cmpint(out[0], ==, 1000);
	g_assert_cmpint(out[1], ==, 500);
	g_assert_cmpint(out[2 * 99], ==, 1000);
	g_assert_cmpint(out[2 * 100], ==, 0);
	g_assert_false(atl_mixer_stream_is_active(stream));
	g_assert_cmpint(atl_mixer_stream_get_position_ms(stream), ==, atl_sound_duration_ms(sound));
	drain_main_context();
	g_assert_cmpint(ended_calls, ==, 1);
	atl_mixer_stream_unref(stream);
	atl_sound_unref(sound);
}

static void test_mix_sum_and_clamp(void)
{
	ATLSound *sound = decode_wav(22050, 1, 100, loud, 0, 0);
	ATLSound *quiet = decode_wav(22050, 2, 100, constant, 0, 0);
	int16_t out[2 * 50];

	ATLMixerStream *a = atl_mixer_stream_new(sound, 1.f, 1.f, 0, 1.f, FALSE);
	ATLMixerStream *b = atl_mixer_stream_new(sound, 1.f, 0.f, 0, 1.f, FALSE);
	atl_mixer_render(out, 10);
	g_assert_cmpint(out[0], ==, G_MAXINT16);
	g_assert_cmpint(out[1], ==, 30000);
	atl_mixer_stream_stop(a);
	atl_mixer_stream_stop(b);
	g_assert_false(atl_mixer_stream_is_active(a));

	ATLMixerStream *c = atl_mixer_stream_new(quiet, 1.f, 1.f, 0, 1.f, FALSE);
	ATLMixerStream *d = atl_mixer_stream_new(quiet, 0.5f, 0.5f, 0, 1.f, FALSE);
	atl_mixer_render(out, 10);
	g_assert_cmpint(out[0], ==, 1500);
	g_assert_cmpint(out[1], ==, 1500);
	atl_mixer_stream_stop(c);
	atl_mixer_stream_stop(d);

	atl_mixer_stream_unref(a);
	atl_mixer_stream_unref(b);
	atl_mixer_stream_unref(c);
	atl_mixer_stream_unref(d);
	atl_sound_unref(sound);
	atl_sound_unref(quiet);
}

static int count_until_silent(int16_t *out, int frames)
{
	int n = 0;
	while (n < frames && out[2 * n] != 0)
		n++;
	return n;
}

static void test_mix_loop_rate_pause(void)
{
	ATLSound *sound = decode_wav(22050, 1, 100, constant, 0, 0);
	int16_t out[2 * 400];

	/* loop 1: played twice */
	ATLMixerStream *stream = atl_mixer_stream_new(sound, 1.f, 1.f, 1, 1.f, FALSE);
	atl_mixer_render(out, 400);
	g_assert_cmpint(count_until_silent(out, 400), ==, 200);
	g_assert_false(atl_mixer_stream_is_active(stream));
	atl_mixer_stream_unref(stream);

	/* rate 2: half the time */
	stream = atl_mixer_stream_new(sound, 1.f, 1.f, 0, 2.f, FALSE);
	atl_mixer_render(out, 400);
	g_assert_cmpint(count_until_silent(out, 400), ==, 50);
	atl_mixer_stream_unref(stream);

	/* loop -1: until stopped */
	stream = atl_mixer_stream_new(sound, 1.f, 1.f, -1, 1.f, FALSE);
	atl_mixer_render(out, 400);
	g_assert_cmpint(count_until_silent(out, 400), ==, 400);
	g_assert_true(atl_mixer_stream_is_active(stream));

	/* paused: silent, keeps its place */
	atl_mixer_stream_set_loop(stream, 0);
	atl_mixer_stream_set_position_ms(stream, 0);
	atl_mixer_render(out, 30);
	atl_mixer_stream_pause(stream);
	g_assert_false(atl_mixer_stream_is_playing(stream));
	atl_mixer_render(out, 100);
	g_assert_cmpint(count_until_silent(out, 100), ==, 0);
	g_assert_true(atl_mixer_stream_is_active(stream));
	atl_mixer_stream_resume(stream);
	atl_mixer_render(out, 100);
	g_assert_cmpint(count_until_silent(out, 100), ==, 70);
	g_assert_false(atl_mixer_stream_is_active(stream));
	atl_mixer_stream_unref(stream);

	atl_sound_unref(sound);
}

int main(int argc, char **argv)
{
	g_test_init(&argc, &argv, NULL);
	atl_mixer_set_test_mode(22050);
	g_test_add_func("/sound/decode/mono", test_decode_mono);
	g_test_add_func("/sound/decode/stereo", test_decode_stereo_keeps_channels);
	g_test_add_func("/sound/decode/high-rate", test_decode_high_rate_resampled);
	g_test_add_func("/sound/decode/truncate", test_decode_truncates);
	g_test_add_func("/sound/decode/too-long", test_decode_too_long);
	g_test_add_func("/sound/decode/garbage", test_decode_garbage);
	g_test_add_func("/sound/decode/fd-range", test_decode_fd_range);
	g_test_add_func("/sound/mix/volume-end", test_mix_volume_and_end);
	g_test_add_func("/sound/mix/sum-clamp", test_mix_sum_and_clamp);
	g_test_add_func("/sound/mix/loop-rate-pause", test_mix_loop_rate_pause);
	return g_test_run();
}
