#include <fcntl.h>
#include <unistd.h>

#include "../defines.h"
#include "../generated_headers/android_media_SoundPool.h"
#include "atl_mixer.h"
#include "atl_sound.h"

/* SoundPool.java keeps the ids, priorities and streams; this is the decoder and the mixer */

JNIEXPORT jint JNICALL Java_android_media_SoundPool_nativeDup(JNIEnv *env, jclass class, jint fd)
{
	return fcntl(fd, F_DUPFD_CLOEXEC, 0);
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeClose(JNIEnv *env, jclass class, jint fd)
{
	close(fd);
}

JNIEXPORT jlong JNICALL Java_android_media_SoundPool_nativeDecode(JNIEnv *env, jclass class, jint fd, jlong offset, jlong length, jlong max_bytes)
{
	ATLSound *sound = atl_sound_decode_fd(fd, offset, length, max_bytes, ATL_SOUND_NO_LIMIT);
	close(fd);
	if (sound)
		atl_mixer_prepare(); // a loaded sound is played soon
	return _INTPTR(sound);
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeSoundRelease(JNIEnv *env, jclass class, jlong sound)
{
	atl_sound_unref(_PTR(sound));
}

JNIEXPORT jlong JNICALL Java_android_media_SoundPool_nativePlay(JNIEnv *env, jclass class, jlong sound, jfloat left, jfloat right, jint loop, jfloat rate)
{
	return _INTPTR(atl_mixer_stream_new(_PTR(sound), left, right, loop, rate, FALSE));
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeStop(JNIEnv *env, jclass class, jlong stream)
{
	atl_mixer_stream_stop(_PTR(stream));
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativePause(JNIEnv *env, jclass class, jlong stream)
{
	atl_mixer_stream_pause(_PTR(stream));
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeResume(JNIEnv *env, jclass class, jlong stream)
{
	atl_mixer_stream_resume(_PTR(stream));
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeSetVolume(JNIEnv *env, jclass class, jlong stream, jfloat left, jfloat right)
{
	atl_mixer_stream_set_volume(_PTR(stream), left, right);
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeSetLoop(JNIEnv *env, jclass class, jlong stream, jint loop)
{
	atl_mixer_stream_set_loop(_PTR(stream), loop);
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeSetRate(JNIEnv *env, jclass class, jlong stream, jfloat rate)
{
	atl_mixer_stream_set_rate(_PTR(stream), rate);
}

JNIEXPORT jboolean JNICALL Java_android_media_SoundPool_nativeIsActive(JNIEnv *env, jclass class, jlong stream)
{
	return atl_mixer_stream_is_active(_PTR(stream));
}

JNIEXPORT jboolean JNICALL Java_android_media_SoundPool_nativeIsPlaying(JNIEnv *env, jclass class, jlong stream)
{
	return atl_mixer_stream_is_playing(_PTR(stream));
}

JNIEXPORT void JNICALL Java_android_media_SoundPool_nativeStreamRelease(JNIEnv *env, jclass class, jlong stream)
{
	atl_mixer_stream_unref(_PTR(stream));
}
