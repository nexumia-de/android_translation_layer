#include <gst/gst.h>

#include "atl_mixer.h"
#include "atl_player.h"
#include "atl_sound.h"

#define RELEASE_DELAY_SECONDS 5
/* shorter files are decoded to memory and played by the mixer, like SoundPool's sounds */
#define CLIP_MAX_MS 10000
#define PREROLL_TIMEOUT (2 * GST_SECOND)
#define PLAY_FLAG_AUDIO 0x2 // GstPlayFlags of playbin: no video, text or visualisation

enum clip_state {
	CLIP_UNKNOWN,
	CLIP_YES,
	CLIP_NO, // too long or not decodable here: GStreamer
};

struct _ATLPlayer {
	char *path;
	char *uri;
	/* a short clip: decoded sound and its mixer stream instead of a pipeline */
	enum clip_state clip;
	ATLSound *sound;
	ATLMixerStream *stream;
	gint64 clip_seek_ms; // position for the next stream
	GstElement *playbin;
	guint bus_watch;
	guint release_source;
	gboolean playing;
	gboolean ended;
	gboolean loop;
	double volume;
	ATLPlayerEndedFunc ended_func;
	gpointer ended_data;
};

static void cancel_release(ATLPlayer *player)
{
	g_clear_handle_id(&player->release_source, g_source_remove);
}

static void release_clip(ATLPlayer *player)
{
	if (player->stream) {
		atl_mixer_stream_set_ended_func(player->stream, NULL, NULL);
		atl_mixer_stream_stop(player->stream);
		g_clear_pointer(&player->stream, atl_mixer_stream_unref);
	}
	g_clear_pointer(&player->sound, atl_sound_unref);
	player->clip_seek_ms = 0;
}

static void release_pipeline(ATLPlayer *player)
{
	cancel_release(player);
	release_clip(player);
	g_clear_handle_id(&player->bus_watch, g_source_remove);
	if (player->playbin) {
		gst_element_set_state(player->playbin, GST_STATE_NULL);
		g_clear_object(&player->playbin);
	}
	player->playing = FALSE;
}

static gboolean release_timeout(gpointer user_data)
{
	ATLPlayer *player = user_data;

	player->release_source = 0;
	/* a paused clip keeps its position */
	if (!player->playing && !(player->stream && atl_mixer_stream_is_active(player->stream)))
		release_pipeline(player);
	return G_SOURCE_REMOVE;
}

static void playback_ended(ATLPlayer *player)
{
	player->playing = FALSE;
	player->ended = TRUE;
	if (player->playbin)
		gst_element_set_state(player->playbin, GST_STATE_PAUSED);
	cancel_release(player);
	player->release_source = g_timeout_add_seconds(RELEASE_DELAY_SECONDS, release_timeout, player);
	if (player->ended_func)
		player->ended_func(player, player->ended_data);
}

static gboolean on_bus_message(GstBus *bus, GstMessage *message, gpointer user_data)
{
	ATLPlayer *player = user_data;

	switch (GST_MESSAGE_TYPE(message)) {
		case GST_MESSAGE_EOS:
			if (player->loop && player->playing)
				gst_element_seek_simple(player->playbin, GST_FORMAT_TIME, GST_SEEK_FLAG_FLUSH, 0);
			else
				playback_ended(player);
			break;
		case GST_MESSAGE_ERROR: {
			GError *error = NULL;

			gst_message_parse_error(message, &error, NULL);
			g_warning("atl_player: %s: %s", player->uri, error->message);
			g_error_free(error);
			/* as Android without an OnErrorListener: the playback is over */
			playback_ended(player);
			break;
		}
		default:
			break;
	}
	return G_SOURCE_CONTINUE;
}

static void schedule_release(ATLPlayer *player)
{
	cancel_release(player);
	player->release_source = g_timeout_add_seconds(RELEASE_DELAY_SECONDS, release_timeout, player);
}

static void clip_ended(ATLMixerStream *stream, gpointer user_data)
{
	ATLPlayer *player = user_data;

	if (stream == player->stream)
		playback_ended(player);
}

/* TRUE: the file is a short clip and decoded */
static gboolean ensure_clip(ATLPlayer *player)
{
	if (player->clip == CLIP_NO || !player->path)
		return FALSE;
	if (player->sound)
		return TRUE;
	player->sound = atl_sound_decode_path(player->path, ATL_SOUND_NO_LIMIT, CLIP_MAX_MS);
	if (!player->sound) {
		if (player->clip == CLIP_UNKNOWN)
			player->clip = CLIP_NO;
		return FALSE;
	}
	player->clip = CLIP_YES;
	return TRUE;
}

static void clip_play(ATLPlayer *player, gboolean restart)
{
	if (player->stream && atl_mixer_stream_is_active(player->stream)) {
		if (restart)
			atl_mixer_stream_set_position_ms(player->stream, 0);
	} else {
		if (player->stream) {
			atl_mixer_stream_set_ended_func(player->stream, NULL, NULL);
			atl_mixer_stream_unref(player->stream);
		}
		player->stream = atl_mixer_stream_new(player->sound, player->volume, player->volume, player->loop ? -1 : 0, 1.f, TRUE);
		atl_mixer_stream_set_position_ms(player->stream, restart ? 0 : player->clip_seek_ms);
		atl_mixer_stream_set_ended_func(player->stream, clip_ended, player);
	}
	player->clip_seek_ms = 0;
	player->ended = FALSE;
	player->playing = TRUE;
	atl_mixer_stream_resume(player->stream);
}

static gboolean ensure_pipeline(ATLPlayer *player)
{
	GstBus *bus;

	if (player->playbin)
		return TRUE;
	if (!player->uri || !gst_init_check(NULL, NULL, NULL))
		return FALSE;
	player->playbin = gst_element_factory_make("playbin3", NULL);
	if (!player->playbin) {
		g_warning("atl_player: GStreamer has no playbin3 element");
		return FALSE;
	}
	g_object_set(player->playbin, "uri", player->uri, "flags", PLAY_FLAG_AUDIO, "volume", player->volume, NULL);
	bus = gst_element_get_bus(player->playbin);
	player->bus_watch = gst_bus_add_watch(bus, on_bus_message, player);
	gst_object_unref(bus);
	player->ended = FALSE;
	return TRUE;
}

/* seeking and the duration need the pipeline to have read the start of the file */
static gboolean ensure_prerolled(ATLPlayer *player)
{
	GstState state;

	if (!ensure_pipeline(player))
		return FALSE;
	gst_element_get_state(player->playbin, &state, NULL, 0);
	if (state < GST_STATE_PAUSED && !player->playing)
		gst_element_set_state(player->playbin, GST_STATE_PAUSED);
	return gst_element_get_state(player->playbin, NULL, NULL, PREROLL_TIMEOUT) != GST_STATE_CHANGE_FAILURE;
}

ATLPlayer *atl_player_new(const char *path)
{
	ATLPlayer *player = g_new0(ATLPlayer, 1);

	player->path = g_strdup(path);
	atl_mixer_prepare(); // a player is made to play soon; opening the output takes 70 to 100 ms
	player->uri = g_filename_to_uri(path, NULL, NULL);
	player->volume = 1.0;
	return player;
}

void atl_player_free(ATLPlayer *player)
{
	release_pipeline(player);
	g_free(player->path);
	g_free(player->uri);
	g_free(player);
}

void atl_player_set_ended_func(ATLPlayer *player, ATLPlayerEndedFunc func, gpointer user_data)
{
	player->ended_func = func;
	player->ended_data = user_data;
}

void atl_player_play(ATLPlayer *player, gboolean restart)
{
	gboolean existed = player->playbin != NULL;

	cancel_release(player);
	if (!existed && ensure_clip(player)) {
		clip_play(player, restart);
		return;
	}
	if (!ensure_pipeline(player))
		return;
	if (existed && (restart || player->ended))
		gst_element_seek_simple(player->playbin, GST_FORMAT_TIME, GST_SEEK_FLAG_FLUSH, 0);
	player->ended = FALSE;
	player->playing = TRUE;
	gst_element_set_state(player->playbin, GST_STATE_PLAYING);
}

void atl_player_pause(ATLPlayer *player)
{
	player->playing = FALSE;
	if (player->stream)
		atl_mixer_stream_pause(player->stream);
	if (player->playbin)
		gst_element_set_state(player->playbin, GST_STATE_PAUSED);
}

void atl_player_stop(ATLPlayer *player)
{
	release_pipeline(player);
}

void atl_player_seek(ATLPlayer *player, gint64 msec)
{
	cancel_release(player);
	if (!player->playbin && ensure_clip(player)) {
		if (player->stream && atl_mixer_stream_is_active(player->stream))
			atl_mixer_stream_set_position_ms(player->stream, msec);
		else
			player->clip_seek_ms = msec;
		player->ended = FALSE;
		if (!player->playing)
			schedule_release(player);
		return;
	}
	if (!ensure_prerolled(player))
		return;
	gst_element_seek_simple(player->playbin, GST_FORMAT_TIME, GST_SEEK_FLAG_FLUSH | GST_SEEK_FLAG_KEY_UNIT, msec * GST_MSECOND);
	player->ended = FALSE;
}

void atl_player_set_loop(ATLPlayer *player, gboolean loop)
{
	player->loop = loop;
	if (player->stream)
		atl_mixer_stream_set_loop(player->stream, loop ? -1 : 0);
}

void atl_player_set_volume(ATLPlayer *player, double volume)
{
	player->volume = volume;
	if (player->stream)
		atl_mixer_stream_set_volume(player->stream, volume, volume);
	if (player->playbin)
		g_object_set(player->playbin, "volume", volume, NULL);
}

gboolean atl_player_is_playing(ATLPlayer *player)
{
	return player->playing;
}

gint64 atl_player_get_duration(ATLPlayer *player)
{
	gint64 duration = 0;
	gboolean had_pipeline = player->playbin != NULL;

	if (!had_pipeline && ensure_clip(player)) {
		duration = atl_sound_duration_ms(player->sound);
		if (!player->playing && !player->release_source)
			schedule_release(player);
		return duration;
	}
	if (ensure_prerolled(player))
		gst_element_query_duration(player->playbin, GST_FORMAT_TIME, &duration);
	if (!had_pipeline)
		release_pipeline(player);
	return duration / GST_MSECOND;
}

gint64 atl_player_get_position(ATLPlayer *player)
{
	gint64 position = 0;

	if (player->stream)
		return atl_mixer_stream_get_position_ms(player->stream);
	if (player->sound)
		return player->clip_seek_ms;
	if (player->playbin)
		gst_element_query_position(player->playbin, GST_FORMAT_TIME, &position);
	return position / GST_MSECOND;
}
