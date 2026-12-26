/* ATLPlayer called from a worker thread while its end arrives on the main context,
 * as apps do with MediaPlayer (WhatsApp at the end of a voice message). */
#include <glib.h>
#include <glib/gstdio.h>
#include <string.h>
#include <unistd.h>

#include "../../src/api-impl-jni/audio/atl_mixer.h"
#include "../../src/api-impl-jni/audio/atl_player.h"

#define RATE 8000

static char *write_silence(int seconds)
{
	guint32 data_size = RATE * seconds * 2;
	guint32 header[11] = {
		GUINT32_TO_LE(0x46464952), GUINT32_TO_LE(36 + data_size), GUINT32_TO_LE(0x45564157), GUINT32_TO_LE(0x20746d66),
		GUINT32_TO_LE(16), GUINT32_TO_LE(1 | 1 << 16), GUINT32_TO_LE(RATE), GUINT32_TO_LE(RATE * 2),
		GUINT32_TO_LE(2 | 16 << 16), GUINT32_TO_LE(0x61746164), GUINT32_TO_LE(data_size)};
	char *zero = g_malloc0(data_size);
	char *path = NULL;
	int fd = g_file_open_tmp("atl-player-test-XXXXXX.wav", &path, NULL);

	g_assert_cmpint(fd, >=, 0);
	g_assert_cmpint(write(fd, header, sizeof(header)), ==, sizeof(header));
	g_assert_cmpint(write(fd, zero, data_size), ==, data_size);
	close(fd);
	g_free(zero);
	return path;
}

struct run {
	const char *path;
	int rounds;
	int seek_ms;
	int end_ms;
	int ended;    // atomic
	int destroyed; // atomic
	GMainLoop *loop;
};

static void on_ended(ATLPlayer *player, gpointer user_data)
{
	struct run *run = user_data;

	/* what an OnCompletionListener does */
	atl_player_is_playing(player);
	atl_player_get_position(player);
	g_atomic_int_inc(&run->ended);
}

static void on_destroy(gpointer user_data)
{
	g_atomic_int_inc(&((struct run *)user_data)->destroyed);
}

static gboolean quit(gpointer loop)
{
	g_main_loop_quit(loop);
	return G_SOURCE_REMOVE;
}

/* the app's thread: plays the last moments of the file, watches the position as WhatsApp does
 * and stops or releases the player when it reaches the end */
static gpointer app_thread(gpointer data)
{
	struct run *run = data;

	for (int i = 0; i < run->rounds; i++) {
		ATLPlayer *player = atl_player_new(run->path);

		atl_player_set_ended_func(player, on_ended, run, on_destroy);
		gint64 give_up = g_get_monotonic_time() + 2 * G_USEC_PER_SEC;

		atl_player_seek(player, run->seek_ms);
		atl_player_play(player, FALSE);
		while (atl_player_get_position(player) < run->end_ms - i % 20 && atl_player_is_playing(player) && g_get_monotonic_time() < give_up)
			g_usleep(200);
		g_usleep(g_random_int_range(0, 3000));
		if (i % 3 == 0)
			atl_player_stop(player);
		else if (i % 3 == 1)
			atl_player_pause(player);
		atl_player_free(player);
	}
	g_idle_add(quit, run->loop);
	return NULL;
}

static void run_players(const char *path, int rounds, int seek_ms, int end_ms)
{
	struct run run = {.path = path, .rounds = rounds, .seek_ms = seek_ms, .end_ms = end_ms};
	GThread *thread;

	run.loop = g_main_loop_new(NULL, FALSE);
	thread = g_thread_new("app", app_thread, &run);
	g_main_loop_run(run.loop);
	g_thread_join(thread);
	/* callbacks that were under way hold the last references */
	for (int i = 0; i < 100 && g_atomic_int_get(&run.destroyed) < rounds; i++) {
		g_main_context_iteration(NULL, FALSE);
		g_usleep(10000);
	}
	g_assert_cmpint(g_atomic_int_get(&run.destroyed), ==, rounds);
	g_assert_cmpint(g_atomic_int_get(&run.ended), <=, rounds);
	g_test_message("%d of %d players ended before their release", g_atomic_int_get(&run.ended), rounds);
	g_main_loop_unref(run.loop);
}

/* longer than a clip: a GStreamer pipeline, its end (or the error of a missing audio output) on the bus */
static void test_pipeline_end_and_release(void)
{
	char *path = write_silence(12);

	run_players(path, 60, 11900, 12000);
	g_unlink(path);
	g_free(path);
}

static int rendering; // atomic

static gpointer render_thread(gpointer data)
{
	int16_t out[2 * 480];

	while (g_atomic_int_get(&rendering)) {
		atl_mixer_render(out, 480);
		g_usleep(1000);
	}
	return NULL;
}

/* a clip: played by the mixer, its end comes as an idle call */
static void test_clip_end_and_release(void)
{
	char *path = write_silence(1);
	GThread *thread;

	atl_mixer_set_test_mode(48000);
	g_atomic_int_set(&rendering, 1);
	thread = g_thread_new("render", render_thread, NULL);
	run_players(path, 100, 950, 1000);
	g_atomic_int_set(&rendering, 0);
	g_thread_join(thread);
	g_unlink(path);
	g_free(path);
}

int main(int argc, char **argv)
{
	g_test_init(&argc, &argv, NULL);
	g_test_add_func("/player/clip-end-and-release", test_clip_end_and_release);
	g_test_add_func("/player/pipeline-end-and-release", test_pipeline_end_and_release);
	return g_test_run();
}
