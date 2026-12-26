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

/*
 * Apps call a MediaPlayer from any thread (WhatsApp stops and releases its
 * players on worker threads), while the end of the playback, GStreamer's bus
 * messages and the delayed release arrive on the main context. So the fields
 * are guarded by the lock, and whatever the main context calls later (bus
 * watch, timeout, the mixer's ended function) holds a reference or finds the
 * player through `players`: an ATLPlayer freed by the app lives until the
 * callback that is running has returned. The ended function is called
 * without the lock, since it calls into the app.
 */
struct _ATLPlayer {
	gatomicrefcount ref;
	GMutex lock;
	gboolean freed; // atl_player_free() was called
	char *path;
	char *uri;
	/* a short clip: decoded sound and its mixer stream instead of a pipeline */
	enum clip_state clip;
	ATLSound *sound;
	ATLMixerStream *stream;
	gint64 clip_seek_ms; // position for the next stream
	GstElement *playbin;
	GstBus *bus; // the playbin's
	guint bus_watch;
	guint release_source;
	gboolean playing;
	gboolean ended;
	gboolean loop;
	double volume;
	ATLPlayerEndedFunc ended_func;
	gpointer ended_data;
	GDestroyNotify ended_destroy;
};

/* the players that are not freed; the mixer's ended function has only a pointer */
static GMutex players_lock;
static GHashTable *players;

static ATLPlayer *player_ref(ATLPlayer *player)
{
	g_atomic_ref_count_inc(&player->ref);
	return player;
}

static void player_unref(gpointer data)
{
	ATLPlayer *player = data;

	if (!g_atomic_ref_count_dec(&player->ref))
		return;
	if (player->ended_destroy)
		player->ended_destroy(player->ended_data);
	g_mutex_clear(&player->lock);
	g_free(player->path);
	g_free(player->uri);
	g_free(player);
}

/* a reference if the pointer is a player that was not freed */
static ATLPlayer *player_ref_live(gpointer pointer)
{
	ATLPlayer *player = NULL;

	g_mutex_lock(&players_lock);
	if (players && g_hash_table_contains(players, pointer))
		player = player_ref(pointer);
	g_mutex_unlock(&players_lock);
	return player;
}

/* calls the ended function, without the lock */
static void notify_ended(ATLPlayer *player)
{
	ATLPlayerEndedFunc func;
	gpointer data;

	g_mutex_lock(&player->lock);
	func = player->freed ? NULL : player->ended_func;
	data = player->ended_data;
	g_mutex_unlock(&player->lock);
	if (func)
		func(player, data);
}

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
	g_clear_object(&player->bus);
	if (player->playbin) {
		gst_element_set_state(player->playbin, GST_STATE_NULL);
		g_clear_object(&player->playbin);
	}
	player->playing = FALSE;
}

static gboolean release_timeout(gpointer user_data)
{
	ATLPlayer *player = user_data;

	g_mutex_lock(&player->lock);
	/* not a timeout that another thread cancelled (and replaced) while this one was starting */
	if (player->release_source == g_source_get_id(g_main_current_source())) {
		player->release_source = 0;
		/* a paused clip keeps its position */
		if (!player->playing && !(player->stream && atl_mixer_stream_is_active(player->stream)))
			release_pipeline(player);
	}
	g_mutex_unlock(&player->lock);
	return G_SOURCE_REMOVE;
}

static void schedule_release(ATLPlayer *player)
{
	cancel_release(player);
	player->release_source = g_timeout_add_seconds_full(G_PRIORITY_DEFAULT, RELEASE_DELAY_SECONDS, release_timeout, player_ref(player), player_unref);
}

/* with the lock; the caller calls notify_ended() after it */
static void playback_ended(ATLPlayer *player)
{
	player->playing = FALSE;
	player->ended = TRUE;
	if (player->playbin)
		gst_element_set_state(player->playbin, GST_STATE_PAUSED);
	schedule_release(player);
}

static gboolean on_bus_message(GstBus *bus, GstMessage *message, gpointer user_data)
{
	ATLPlayer *player = user_data;
	gboolean ended = FALSE;

	g_mutex_lock(&player->lock);
	/* another thread may have released this pipeline (or built the next one) since the message was posted */
	if (bus != player->bus) {
		g_mutex_unlock(&player->lock);
		return G_SOURCE_CONTINUE;
	}
	switch (GST_MESSAGE_TYPE(message)) {
		case GST_MESSAGE_EOS:
			if (player->loop && player->playing) {
				gst_element_seek_simple(player->playbin, GST_FORMAT_TIME, GST_SEEK_FLAG_FLUSH, 0);
			} else {
				playback_ended(player);
				ended = TRUE;
			}
			break;
		case GST_MESSAGE_ERROR: {
			GError *error = NULL;

			gst_message_parse_error(message, &error, NULL);
			g_warning("atl_player: %s: %s", player->uri, error->message);
			g_error_free(error);
			/* as Android without an OnErrorListener: the playback is over */
			playback_ended(player);
			ended = TRUE;
			break;
		}
		default:
			break;
	}
	g_mutex_unlock(&player->lock);
	if (ended)
		notify_ended(player);
	return G_SOURCE_CONTINUE;
}

static void clip_ended(ATLMixerStream *stream, gpointer user_data)
{
	ATLPlayer *player = player_ref_live(user_data);
	gboolean ended = FALSE;

	if (!player)
		return;
	g_mutex_lock(&player->lock);
	if (stream == player->stream) {
		playback_ended(player);
		ended = TRUE;
	}
	g_mutex_unlock(&player->lock);
	if (ended)
		notify_ended(player);
	player_unref(player);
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
	player->bus = gst_element_get_bus(player->playbin);
	player->bus_watch = gst_bus_add_watch_full(player->bus, G_PRIORITY_DEFAULT, on_bus_message, player_ref(player), player_unref);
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

	g_atomic_ref_count_init(&player->ref);
	g_mutex_init(&player->lock);
	player->path = g_strdup(path);
	atl_mixer_prepare(); // a player is made to play soon; opening the output takes 70 to 100 ms
	player->uri = g_filename_to_uri(path, NULL, NULL);
	player->volume = 1.0;
	g_mutex_lock(&players_lock);
	if (!players)
		players = g_hash_table_new(NULL, NULL);
	g_hash_table_add(players, player);
	g_mutex_unlock(&players_lock);
	return player;
}

void atl_player_free(ATLPlayer *player)
{
	g_mutex_lock(&players_lock);
	g_hash_table_remove(players, player);
	g_mutex_unlock(&players_lock);
	g_mutex_lock(&player->lock);
	player->freed = TRUE;
	release_pipeline(player);
	g_mutex_unlock(&player->lock);
	player_unref(player);
}

void atl_player_set_ended_func(ATLPlayer *player, ATLPlayerEndedFunc func, gpointer user_data, GDestroyNotify destroy)
{
	g_mutex_lock(&player->lock);
	player->ended_func = func;
	player->ended_data = user_data;
	player->ended_destroy = destroy;
	g_mutex_unlock(&player->lock);
}

void atl_player_play(ATLPlayer *player, gboolean restart)
{
	gboolean existed;

	g_mutex_lock(&player->lock);
	existed = player->playbin != NULL;
	cancel_release(player);
	if (!existed && ensure_clip(player)) {
		clip_play(player, restart);
	} else if (ensure_pipeline(player)) {
		if (existed && (restart || player->ended))
			gst_element_seek_simple(player->playbin, GST_FORMAT_TIME, GST_SEEK_FLAG_FLUSH, 0);
		player->ended = FALSE;
		player->playing = TRUE;
		gst_element_set_state(player->playbin, GST_STATE_PLAYING);
	}
	g_mutex_unlock(&player->lock);
}

void atl_player_pause(ATLPlayer *player)
{
	g_mutex_lock(&player->lock);
	player->playing = FALSE;
	if (player->stream)
		atl_mixer_stream_pause(player->stream);
	if (player->playbin)
		gst_element_set_state(player->playbin, GST_STATE_PAUSED);
	g_mutex_unlock(&player->lock);
}

void atl_player_stop(ATLPlayer *player)
{
	g_mutex_lock(&player->lock);
	release_pipeline(player);
	g_mutex_unlock(&player->lock);
}

void atl_player_seek(ATLPlayer *player, gint64 msec)
{
	g_mutex_lock(&player->lock);
	cancel_release(player);
	if (!player->playbin && ensure_clip(player)) {
		if (player->stream && atl_mixer_stream_is_active(player->stream))
			atl_mixer_stream_set_position_ms(player->stream, msec);
		else
			player->clip_seek_ms = msec;
		player->ended = FALSE;
		if (!player->playing)
			schedule_release(player);
	} else if (ensure_prerolled(player)) {
		gst_element_seek_simple(player->playbin, GST_FORMAT_TIME, GST_SEEK_FLAG_FLUSH | GST_SEEK_FLAG_KEY_UNIT, msec * GST_MSECOND);
		player->ended = FALSE;
	}
	g_mutex_unlock(&player->lock);
}

void atl_player_set_loop(ATLPlayer *player, gboolean loop)
{
	g_mutex_lock(&player->lock);
	player->loop = loop;
	if (player->stream)
		atl_mixer_stream_set_loop(player->stream, loop ? -1 : 0);
	g_mutex_unlock(&player->lock);
}

void atl_player_set_volume(ATLPlayer *player, double volume)
{
	g_mutex_lock(&player->lock);
	player->volume = volume;
	if (player->stream)
		atl_mixer_stream_set_volume(player->stream, volume, volume);
	if (player->playbin)
		g_object_set(player->playbin, "volume", volume, NULL);
	g_mutex_unlock(&player->lock);
}

gboolean atl_player_is_playing(ATLPlayer *player)
{
	gboolean playing;

	g_mutex_lock(&player->lock);
	playing = player->playing;
	g_mutex_unlock(&player->lock);
	return playing;
}

gint64 atl_player_get_duration(ATLPlayer *player)
{
	gint64 duration = 0;
	gboolean had_pipeline;

	g_mutex_lock(&player->lock);
	had_pipeline = player->playbin != NULL;
	if (!had_pipeline && ensure_clip(player)) {
		duration = atl_sound_duration_ms(player->sound) * GST_MSECOND;
		if (!player->playing && !player->release_source)
			schedule_release(player);
	} else {
		if (ensure_prerolled(player))
			gst_element_query_duration(player->playbin, GST_FORMAT_TIME, &duration);
		if (!had_pipeline)
			release_pipeline(player);
	}
	g_mutex_unlock(&player->lock);
	return duration / GST_MSECOND;
}

gint64 atl_player_get_position(ATLPlayer *player)
{
	gint64 position = 0;

	g_mutex_lock(&player->lock);
	if (player->stream)
		position = atl_mixer_stream_get_position_ms(player->stream) * GST_MSECOND;
	else if (player->sound)
		position = player->clip_seek_ms * GST_MSECOND;
	else if (player->playbin)
		gst_element_query_position(player->playbin, GST_FORMAT_TIME, &position);
	g_mutex_unlock(&player->lock);
	return position / GST_MSECOND;
}
