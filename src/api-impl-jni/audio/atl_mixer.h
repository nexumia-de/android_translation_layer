#ifndef ATL_MIXER_H
#define ATL_MIXER_H

#include <glib.h>
#include <stdint.h>

#include "atl_sound.h"

/*
 * One mixer per process for decoded sounds (SoundPool, short MediaPlayer
 * clips), like Android's AudioFlinger mixes its tracks: one thread and one
 * ALSA stream (the path AudioTrack uses) while anything plays, closed 30 s
 * after the last sound ended. No GStreamer, no GL, no thread per
 * sound. All functions are thread-safe.
 */
typedef struct _ATLMixerStream ATLMixerStream;
/* called on the default main context after the stream played to its end (not after stop) */
typedef void (*ATLMixerEndedFunc)(ATLMixerStream *stream, gpointer user_data);

/* opens the output now, so that the first sound starts without the delay of opening it */
void atl_mixer_prepare(void);

/* loop: 0 plays once, n plays n + 1 times, -1 forever; rate: 0.125 to 8.
 * The caller owns the returned reference. */
ATLMixerStream *atl_mixer_stream_new(ATLSound *sound, float left, float right, int loop, float rate, gboolean paused);
void atl_mixer_stream_unref(ATLMixerStream *stream);
void atl_mixer_stream_set_ended_func(ATLMixerStream *stream, ATLMixerEndedFunc func, gpointer user_data);
void atl_mixer_stream_pause(ATLMixerStream *stream);
void atl_mixer_stream_resume(ATLMixerStream *stream);
/* ends the stream now; it cannot be resumed */
void atl_mixer_stream_stop(ATLMixerStream *stream);
void atl_mixer_stream_set_volume(ATLMixerStream *stream, float left, float right);
void atl_mixer_stream_set_rate(ATLMixerStream *stream, float rate);
void atl_mixer_stream_set_loop(ATLMixerStream *stream, int loop);
/* not yet ended or stopped */
gboolean atl_mixer_stream_is_active(ATLMixerStream *stream);
gboolean atl_mixer_stream_is_playing(ATLMixerStream *stream);
gint64 atl_mixer_stream_get_position_ms(ATLMixerStream *stream);
void atl_mixer_stream_set_position_ms(ATLMixerStream *stream, gint64 msec);

/* for tests: no thread and no ALSA; atl_mixer_render() pulls the mix */
void atl_mixer_set_test_mode(int out_rate);
void atl_mixer_render(int16_t *out, int frames);

#endif
