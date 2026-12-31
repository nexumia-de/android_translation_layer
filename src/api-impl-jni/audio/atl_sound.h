#ifndef ATL_SOUND_H
#define ATL_SOUND_H

#include <glib.h>
#include <stdint.h>

/*
 * A sound decoded to 16-bit PCM in memory, as Android's SoundPool keeps it
 * (frameworks/base/media/jni/soundpool/Sound.cpp): mono stays mono, other
 * layouts become stereo, the sample rate is kept up to 48 kHz. Immutable
 * after decoding, shared by reference between the streams that play it.
 */
typedef struct {
	gatomicrefcount ref;
	int16_t *data; // interleaved
	gint64 frames;
	int channels; // 1 or 2
	int rate;
} ATLSound;

#define ATL_SOUND_NO_LIMIT 0

/*
 * Decodes the media file in fd from offset; length < 0: to the end of the file.
 * The fd's file position is not used or changed; the caller keeps the fd.
 * max_bytes: the PCM is truncated there (0: no limit).
 * max_ms: fails (NULL) if the sound is longer (0: no limit).
 * Returns NULL if the data cannot be decoded.
 */
ATLSound *atl_sound_decode_fd(int fd, gint64 offset, gint64 length, gint64 max_bytes, gint64 max_ms);
ATLSound *atl_sound_decode_path(const char *path, gint64 max_bytes, gint64 max_ms);
ATLSound *atl_sound_ref(ATLSound *sound);
void atl_sound_unref(ATLSound *sound);
gint64 atl_sound_duration_ms(ATLSound *sound);

#endif
