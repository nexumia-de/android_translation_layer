#include <ctype.h>
#include <grp.h>
#include <pwd.h>
#include <stdlib.h>
#include <sys/resource.h>
#include <time.h>

#include "../generated_headers/android_os_Process.h"

JNIEXPORT jboolean JNICALL Java_android_os_Process_is64Bit(JNIEnv *env, jclass this)
{
#ifdef __LP64__
	return 1;
#else
	return 0;
#endif
}

JNIEXPORT jint JNICALL Java_android_os_Process_getThreadPriority(JNIEnv *env, jclass this, jint tid)
{
	return getpriority(PRIO_PROCESS, tid);
}

JNIEXPORT jlong JNICALL Java_android_os_Process_getElapsedCpuTime(JNIEnv *env, jclass this)
{
	struct timespec now;
	if (clock_gettime(CLOCK_PROCESS_CPUTIME_ID, &now) != 0)
		return 0;
	return now.tv_sec * 1000 + now.tv_nsec / 1000000;
}

/* -1 when there is no such name; a string of digits is the id itself (like AOSP) */
static jint id_for_name(JNIEnv *env, jstring name, int group)
{
	if (!name)
		return -1;
	const char *str = (*env)->GetStringUTFChars(env, name, NULL);
	if (!str)
		return -1;
	jint id = -1;
	const char *p = str;
	while (*p && isdigit((unsigned char)*p))
		p++;
	if (*str && !*p) {
		id = (jint)strtol(str, NULL, 10);
	} else if (group) {
		struct group *gr = getgrnam(str);
		if (gr)
			id = gr->gr_gid;
	} else {
		struct passwd *pw = getpwnam(str);
		if (pw)
			id = pw->pw_uid;
	}
	(*env)->ReleaseStringUTFChars(env, name, str);
	return id;
}

JNIEXPORT jint JNICALL Java_android_os_Process_getUidForName(JNIEnv *env, jclass this, jstring name)
{
	return id_for_name(env, name, 0);
}

JNIEXPORT jint JNICALL Java_android_os_Process_getGidForName(JNIEnv *env, jclass this, jstring name)
{
	return id_for_name(env, name, 1);
}
