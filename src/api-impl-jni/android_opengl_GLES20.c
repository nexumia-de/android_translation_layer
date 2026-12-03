#include "defines.h"
#include "util.h"
#include <GLES2/gl2.h>
#include <jni.h>
#include <stdint.h>

#include "../libandroid/native_window.h"

#include "generated_headers/android_opengl_GLES20.h"

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetString(JNIEnv *env, jclass, jint name)
{
	const char *chars = (const char *)glGetString((GLenum)name);
	return _JSTRING(chars);
}

JNIEXPORT jint JNICALL Java_android_opengl_GLES20_glGetError(JNIEnv *env, jclass)
{
	return (jint)glGetError();
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetIntegerv__I_3II(JNIEnv *env, jclass, jint pname, jintArray params_ref, jint offset)
{
	jint *params = (*env)->GetIntArrayElements(env, params_ref, NULL);
	glGetIntegerv((GLenum)pname, params + offset);
	(*env)->ReleaseIntArrayElements(env, params_ref, params, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glEnableVertexAttribArray(JNIEnv *env, jclass, jint index)
{
	glEnableVertexAttribArray((GLuint)index);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttribPointerBounds(JNIEnv *env, jclass, jint index, jint size, jint type, jboolean normalized, jint stride, jobject pointer, jint count)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *pixels = get_nio_buffer(env, pointer, &array_ref, &array);

	glVertexAttribPointer(index, size, type, normalized, stride, pixels);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDisable(JNIEnv *env, jclass, jint cap)
{
	glDisable((GLenum)cap);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glActiveTexture(JNIEnv *env, jclass, jint texture)
{
	glActiveTexture((GLenum)texture);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glEnable(JNIEnv *env, jclass, jint cap)
{
	glEnable((GLenum)cap);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glFrontFace(JNIEnv *env, jclass, jint mode)
{
	glEnable((GLenum)mode);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glViewport(JNIEnv *env, jclass, jint x, jint y, jint width, jint height)
{
	glViewport((GLint)x, (GLint)y, (GLsizei)width, (GLsizei)height);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenTextures__I_3II(JNIEnv *env, jclass, jint n, jintArray textures_ref, jint offset)
{
	jint *textures = (*env)->GetIntArrayElements(env, textures_ref, NULL);
	glGenTextures((GLsizei)n, (GLuint *)textures + offset);
	(*env)->ReleaseIntArrayElements(env, textures_ref, textures, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBindTexture(JNIEnv *env, jclass, jint target, jint texture)
{
	glBindTexture((GLenum)target, (GLuint)texture);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexImage2D(JNIEnv *env, jclass, jint target, jint level, jint internalformat, jint width, jint height, jint border, jint format, jint type, jobject pixels_buf)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *pixels = get_nio_buffer(env, pixels_buf, &array_ref, &array);
	glTexImage2D((GLenum)target, (GLint)level, (GLint)internalformat, (GLsizei)width, (GLsizei)height, (GLint)border, (GLenum)format, (GLenum)type, pixels);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexSubImage2D(JNIEnv *env, jclass, jint target, jint level, jint xoffset, jint yoffset, jint width, jint height, jint format, jint type, jobject pixels_buf)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *pixels = get_nio_buffer(env, pixels_buf, &array_ref, &array);
	glTexSubImage2D((GLenum)target, (GLint)level, (GLint)xoffset, (GLint)yoffset, (GLsizei)width, (GLsizei)height, (GLenum)format, (GLenum)type, pixels);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexParameterf(JNIEnv *env, jclass, jint target, jint pname, jfloat param)
{
	glTexParameterf((GLenum)target, (GLenum)pname, (GLfloat)param);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenBuffers__I_3II(JNIEnv *env, jclass, jint n, jintArray buffers_ref, jint offset)
{
	jint *buffers = (*env)->GetIntArrayElements(env, buffers_ref, NULL);
	glGenBuffers((GLsizei)n, (GLuint *)buffers + offset);
	(*env)->ReleaseIntArrayElements(env, buffers_ref, buffers, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBindBuffer(JNIEnv *env, jclass, jint target, jint buffer)
{
	glBindBuffer((GLenum)target, (GLuint)buffer);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBufferData(JNIEnv *env, jclass, jint target, jint size, jobject data_buf, jint usage)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *data = get_nio_buffer(env, data_buf, &array_ref, &array);
	glBufferData((GLenum)target, (GLsizeiptr)size, data, (GLenum)usage);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDisableVertexAttribArray(JNIEnv *env, jclass, jint index)
{
	glDisableVertexAttribArray((GLuint)index);
}

JNIEXPORT jint JNICALL Java_android_opengl_GLES20_glCreateShader(JNIEnv *env, jclass, jint type)
{
	return (jint)glCreateShader((GLenum)type);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glShaderSource(JNIEnv *env, jclass, jint shader, jstring string)
{
	const char *nativeString = (*env)->GetStringUTFChars(env, string, NULL);
	const char *strings[] = {nativeString};
	glShaderSource(shader, 1, strings, 0);
	(*env)->ReleaseStringUTFChars(env, string, nativeString);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glCompileShader(JNIEnv *env, jclass, jint shader)
{
	glCompileShader((GLuint)shader);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetShaderiv__II_3II(JNIEnv *env, jclass, jint shader, jint pname, jintArray params_ref, jint offset)
{
	jint *params = (*env)->GetIntArrayElements(env, params_ref, NULL);
	glGetShaderiv((GLuint)shader, (GLenum)pname, params + offset);
	(*env)->ReleaseIntArrayElements(env, params_ref, params, 0);
}

JNIEXPORT jint JNICALL Java_android_opengl_GLES20_glCreateProgram(JNIEnv *env, jclass)
{
	return (jint)glCreateProgram();
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glAttachShader(JNIEnv *env, jclass, jint program, jint shader)
{
	glAttachShader((GLuint)program, (GLuint)shader);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBindAttribLocation(JNIEnv *env, jclass, jint program, jint index, jstring name)
{
	const char *nativeName = (*env)->GetStringUTFChars(env, name, NULL);
	glBindAttribLocation((GLuint)program, (GLuint)index, nativeName);
	(*env)->ReleaseStringUTFChars(env, name, nativeName);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glLinkProgram(JNIEnv *env, jclass, jint program)
{
	glLinkProgram((GLuint)program);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetProgramiv__II_3II(JNIEnv *env, jclass, jint program, jint pname, jintArray params_ref, jint offset)
{
	jint *params = (*env)->GetIntArrayElements(env, params_ref, NULL);
	glGetProgramiv((GLuint)program, (GLenum)pname, params + offset);
	(*env)->ReleaseIntArrayElements(env, params_ref, params, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetActiveAttrib__III_3II_3II_3II_3BI(JNIEnv *env, jclass, jint program, jint index, jint bufsize, jintArray length_ref, jint lengthOffset, jintArray size_ref, jint sizeOffset, jintArray type_ref, jint typeOffset, jbyteArray name_ref, jint nameOffset)
{
	jint *length = (*env)->GetIntArrayElements(env, length_ref, NULL);
	jint *size = (*env)->GetIntArrayElements(env, size_ref, NULL);
	jint *type = (*env)->GetIntArrayElements(env, type_ref, NULL);
	jbyte *name = (*env)->GetByteArrayElements(env, name_ref, NULL);
	glGetActiveAttrib((GLuint)program, (GLuint)index, (GLsizei)bufsize, (GLsizei *)length + lengthOffset, (GLint *)size + sizeOffset, (GLenum *)type + typeOffset, (char *)name + nameOffset);
	(*env)->ReleaseByteArrayElements(env, name_ref, name, 0);
	(*env)->ReleaseIntArrayElements(env, type_ref, type, 0);
	(*env)->ReleaseIntArrayElements(env, size_ref, size, 0);
	(*env)->ReleaseIntArrayElements(env, length_ref, length, 0);
}

JNIEXPORT jint JNICALL Java_android_opengl_GLES20_glGetAttribLocation(JNIEnv *env, jclass, jint program, jstring name)
{
	const char *nativeName = (*env)->GetStringUTFChars(env, name, NULL);
	jint ret = glGetAttribLocation((GLuint)program, nativeName);
	(*env)->ReleaseStringUTFChars(env, name, nativeName);
	return ret;
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetActiveUniform__III_3II_3II_3II_3BI(JNIEnv *env, jclass, jint program, jint index, jint bufsize, jintArray length_ref, jint lengthOffset, jintArray size_ref, jint sizeOffset, jintArray type_ref, jint typeOffset, jbyteArray name_ref, jint nameOffset)
{
	jint *length = (*env)->GetIntArrayElements(env, length_ref, NULL);
	jint *size = (*env)->GetIntArrayElements(env, size_ref, NULL);
	jint *type = (*env)->GetIntArrayElements(env, type_ref, NULL);
	jbyte *name = (*env)->GetByteArrayElements(env, name_ref, NULL);
	glGetActiveUniform((GLuint)program, (GLuint)index, (GLsizei)bufsize, (GLsizei *)length + lengthOffset, (GLint *)size + sizeOffset, (GLenum *)type + typeOffset, (char *)name + nameOffset);
	(*env)->ReleaseByteArrayElements(env, name_ref, name, 0);
	(*env)->ReleaseIntArrayElements(env, type_ref, type, 0);
	(*env)->ReleaseIntArrayElements(env, size_ref, size, 0);
	(*env)->ReleaseIntArrayElements(env, length_ref, length, 0);
}

JNIEXPORT jint JNICALL Java_android_opengl_GLES20_glGetUniformLocation(JNIEnv *env, jclass, jint program, jstring name)
{
	const char *nativeName = (*env)->GetStringUTFChars(env, name, NULL);
	jint ret = glGetUniformLocation((GLuint)program, nativeName);
	(*env)->ReleaseStringUTFChars(env, name, nativeName);
	return ret;
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteShader(JNIEnv *env, jclass, jint shader)
{
	glDeleteShader((GLuint)shader);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteTextures(JNIEnv *env, jclass, jint n, jintArray textures, jint offset)
{
	jint *tex = (*env)->GetIntArrayElements(env, textures, NULL);

	glDeleteTextures((GLsizei)n, (const GLuint *)tex + (4 * offset));

	(*env)->ReleaseIntArrayElements(env, textures, tex, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUseProgram(JNIEnv *env, jclass, jint program)
{
	glUseProgram((GLuint)program);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttribPointer(JNIEnv *env, jclass, jint indx, jint size, jint type, jboolean normalized, jint stride, jint offset)
{
	glVertexAttribPointer((GLuint)indx, (GLint)size, (GLenum)type, (GLboolean)normalized, (GLsizei)stride, (GLvoid *)(intptr_t)offset);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniformMatrix4fv__IIZ_3FI(JNIEnv *env, jclass, jint location, jint count, jboolean transpose, jfloatArray value_ref, jint offset)
{
	jfloat *value = (*env)->GetFloatArrayElements(env, value_ref, NULL);
	glUniformMatrix4fv((GLint)location, (GLsizei)count, (GLboolean)transpose, (GLfloat *)value);
	(*env)->ReleaseFloatArrayElements(env, value_ref, value, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform1i(JNIEnv *env, jclass, jint location, jint x)
{
	glUniform1i((GLint)location, (GLint)x);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform4f(JNIEnv *env, jclass, jint location, jfloat x, jfloat y, jfloat z, jfloat w)
{
	glUniform4f((GLint)location, (GLfloat)x, (GLfloat)y, (GLfloat)z, (GLfloat)w);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDrawArrays(JNIEnv *env, jclass, jint mode, jint first, jint count)
{
	glDrawArrays((GLenum)mode, (GLint)first, (GLsizei)count);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDrawElements(JNIEnv *env, jclass, jint mode, jint count, jint type, jobject indices)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *data = get_nio_buffer(env, indices, &array_ref, &array);

	glDrawElements((GLenum)mode, (GLsizei)type, (GLenum)type, data);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glClearColor(JNIEnv *env, jclass, jfloat red, jfloat green, jfloat blue, jfloat alpha)
{
	glClearColor((GLclampf)red, (GLclampf)green, (GLclampf)blue, (GLclampf)alpha);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glClear(JNIEnv *env, jclass, jint mask)
{
	glClear((GLbitfield)mask);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBlendFunc(JNIEnv *env, jclass, jint sfactor, jint dfactor)
{
	glBlendFunc((GLenum)sfactor, (GLenum)dfactor);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetFloatv__I_3FI(JNIEnv *env, jclass this, jint pname, jfloatArray params_ref, jint offset)
{
	GLfloat *params_base = (GLfloat *)(*env)->GetPrimitiveArrayCritical(env, params_ref, 0);
	GLfloat *params = params_base + offset;

	glGetFloatv((GLenum)pname, params);

	(*env)->ReleasePrimitiveArrayCritical(env, params_ref, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glFlush(JNIEnv *env, jclass this)
{
	glFlush();
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glReadPixels(JNIEnv *env, jclass this, jint x, jint y, jint width, jint height, jint format, jint type, jobject pixels_buf)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *pixels = get_nio_buffer(env, pixels_buf, &array_ref, &array);
	glReadPixels(x, y, width, height, format, type, pixels);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glPixelStorei(JNIEnv *env, jclass this, jint pname, jint param)
{
	glPixelStorei((GLenum)pname, (GLint)param);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexParameteri(JNIEnv *env, jclass this, jint target, jint pname, jint param)
{
	glTexParameteri((GLenum)target, (GLenum)pname, (GLint)param);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetShaderiv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass this, jint shader, jint pname, jobject params_buf)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *params = get_nio_buffer(env, params_buf, &array_ref, &array);
	glGetShaderiv((GLuint)shader, (GLenum)pname, (GLint *)params);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetProgramiv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass this, jint program, jint pname, jobject params_buf)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *params = get_nio_buffer(env, params_buf, &array_ref, &array);
	glGetProgramiv((GLuint)program, (GLenum)pname, (GLint *)params);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDepthMask(JNIEnv *env, jclass this, jboolean flag)
{
	glDepthMask((GLboolean)flag);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBlendFuncSeparate(JNIEnv *env, jclass this, jint srcRGB, jint dstRGB, jint srcAlpha, jint dstAlpha)
{
	glBlendFuncSeparate((GLenum)srcRGB, (GLenum)dstRGB, (GLenum)srcAlpha, (GLenum)dstAlpha);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenFramebuffers__I_3II(JNIEnv *env, jclass this, jint n, jintArray framebuffers_ref, jint offset)
{
	GLuint *framebuffers = (*env)->GetPrimitiveArrayCritical(env, framebuffers_ref, 0);
	glGenFramebuffers((GLsizei)n, framebuffers + offset);
	(*env)->ReleasePrimitiveArrayCritical(env, framebuffers_ref, framebuffers, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBindFramebuffer(JNIEnv *env, jclass this, jint target, jint framebuffer)
{
	bionic_glBindFramebuffer((GLenum)target, (GLuint)framebuffer);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glFramebufferTexture2D(JNIEnv *env, jclass this, jint target, jint attachment, jint textarget, jint texture, jint level)
{
	glFramebufferTexture2D((GLenum)target, (GLenum)attachment, (GLenum)textarget, (GLuint)texture, (GLint)level);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBindRenderbuffer(JNIEnv *env, jclass this, jint target, jint renderbuffer)
{
	glBindRenderbuffer((GLenum)target, (GLuint)renderbuffer);
}

JNIEXPORT jint JNICALL Java_android_opengl_GLES20_glCheckFramebufferStatus(JNIEnv *env, jclass this, jint target)
{
	return (jint)glCheckFramebufferStatus((GLenum)target);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteFramebuffers__I_3II(JNIEnv *env, jclass this, jint n, jintArray framebuffers_ref, jint offset)
{
	GLuint *framebuffers = (*env)->GetPrimitiveArrayCritical(env, framebuffers_ref, 0);
	glDeleteFramebuffers((GLsizei)n, framebuffers + offset);
	(*env)->ReleasePrimitiveArrayCritical(env, framebuffers_ref, framebuffers, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteProgram(JNIEnv *env, jclass this, jint program)
{
	glDeleteProgram((GLuint)program);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetFloatv__ILjava_nio_FloatBuffer_2(JNIEnv *env, jclass this, jint pname, jobject params_buf)
{
	jarray array_ref;
	jbyte *array;
	GLvoid *params = get_nio_buffer(env, params_buf, &array_ref, &array);
	glGetFloatv((GLenum)pname, (GLfloat *)params);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenerateMipmap(JNIEnv *env, jclass this, jint pname)
{
	glGenerateMipmap((GLenum)pname);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glLineWidth(JNIEnv *env, jclass this, jfloat width)
{
	glLineWidth((GLfloat)width);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glColorMask(JNIEnv *env, jclass this, jboolean red, jboolean green, jboolean blue, jboolean alpha)
{
	glColorMask((GLboolean)red, (GLboolean)green, (GLboolean)blue, (GLboolean)alpha);
}

/* the data from the buffer's contents, not the buffer object itself */
JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBufferSubData(JNIEnv *env, jclass this, jint target, jint offset, jint size, jobject data_buf)
{
	jarray array_ref;
	jbyte *array;
	void *data = get_nio_buffer(env, data_buf, &array_ref, &array);
	glBufferSubData((GLenum)target, (GLintptr)offset, (GLsizeiptr)size, data);
	release_nio_buffer(env, array_ref, array);
}

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetShaderInfoLog(JNIEnv *env, jclass this, jint shader)
{
	GLsizei bufSize;
	glGetShaderiv((GLuint)shader, GL_INFO_LOG_LENGTH, &bufSize);

	jstring output;
	if (bufSize == 0) {
		char cstring = 0;
		output = _JSTRING(&cstring);
	} else {
		GLchar *infoLog = malloc(sizeof(GLchar) * bufSize + 1);
		GLsizei length;
		glGetShaderInfoLog((GLuint)shader, bufSize, &length, infoLog);
		output = _JSTRING(infoLog);
		free(infoLog);
	}
	return output;
}

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetActiveUniform__IILjava_nio_IntBuffer_2Ljava_nio_IntBuffer_2(JNIEnv *env, jclass this, jint program, jint index, jobject buffer_1, jobject buffer_2)
{
	char *name = malloc(512);
	glGetActiveUniform((GLuint)program, (GLuint)index, 512, NULL, NULL, NULL, name);
	jstring output = _JSTRING(name);
	free(name);
	return output;
}

/* the rest of the GLES20 natives, generated from the C prototypes in GLES20.java */

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBlendColor(JNIEnv *env, jclass clazz, jfloat red, jfloat green, jfloat blue, jfloat alpha)
{
	glBlendColor((GLclampf)red, (GLclampf)green, (GLclampf)blue, (GLclampf)alpha);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBlendEquation(JNIEnv *env, jclass clazz, jint mode)
{
	glBlendEquation((GLenum)mode);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glBlendEquationSeparate(JNIEnv *env, jclass clazz, jint modeRGB, jint modeAlpha)
{
	glBlendEquationSeparate((GLenum)modeRGB, (GLenum)modeAlpha);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glClearDepthf(JNIEnv *env, jclass clazz, jfloat depth)
{
	glClearDepthf((GLclampf)depth);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glClearStencil(JNIEnv *env, jclass clazz, jint s)
{
	glClearStencil((GLint)s);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glCompressedTexImage2D(JNIEnv *env, jclass clazz, jint target, jint level, jint internalformat, jint width, jint height, jint border, jint imageSize, jobject data)
{
	jarray data_ref;
	jbyte *data_array;
	void *data_ptr = get_nio_buffer(env, data, &data_ref, &data_array);
	glCompressedTexImage2D((GLenum)target, (GLint)level, (GLenum)internalformat, (GLsizei)width, (GLsizei)height, (GLint)border, (GLsizei)imageSize, (const GLvoid *)data_ptr);
	release_nio_buffer(env, data_ref, data_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glCompressedTexSubImage2D(JNIEnv *env, jclass clazz, jint target, jint level, jint xoffset, jint yoffset, jint width, jint height, jint format, jint imageSize, jobject data)
{
	jarray data_ref;
	jbyte *data_array;
	void *data_ptr = get_nio_buffer(env, data, &data_ref, &data_array);
	glCompressedTexSubImage2D((GLenum)target, (GLint)level, (GLint)xoffset, (GLint)yoffset, (GLsizei)width, (GLsizei)height, (GLenum)format, (GLsizei)imageSize, (const GLvoid *)data_ptr);
	release_nio_buffer(env, data_ref, data_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glCopyTexImage2D(JNIEnv *env, jclass clazz, jint target, jint level, jint internalformat, jint x, jint y, jint width, jint height, jint border)
{
	glCopyTexImage2D((GLenum)target, (GLint)level, (GLenum)internalformat, (GLint)x, (GLint)y, (GLsizei)width, (GLsizei)height, (GLint)border);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glCopyTexSubImage2D(JNIEnv *env, jclass clazz, jint target, jint level, jint xoffset, jint yoffset, jint x, jint y, jint width, jint height)
{
	glCopyTexSubImage2D((GLenum)target, (GLint)level, (GLint)xoffset, (GLint)yoffset, (GLint)x, (GLint)y, (GLsizei)width, (GLsizei)height);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glCullFace(JNIEnv *env, jclass clazz, jint mode)
{
	glCullFace((GLenum)mode);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteBuffers__I_3II(JNIEnv *env, jclass clazz, jint n, jintArray buffers, jint offset)
{
	jint *buffers_base = buffers ? (*env)->GetPrimitiveArrayCritical(env, buffers, NULL) : NULL;
	glDeleteBuffers((GLsizei)n, (const GLuint *)(buffers_base ? buffers_base + offset : NULL));
	if (buffers_base)
		(*env)->ReleasePrimitiveArrayCritical(env, buffers, buffers_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteBuffers__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject buffers)
{
	jarray buffers_ref;
	jbyte *buffers_array;
	void *buffers_ptr = get_nio_buffer(env, buffers, &buffers_ref, &buffers_array);
	glDeleteBuffers((GLsizei)n, (const GLuint *)buffers_ptr);
	release_nio_buffer(env, buffers_ref, buffers_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteFramebuffers__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject framebuffers)
{
	jarray framebuffers_ref;
	jbyte *framebuffers_array;
	void *framebuffers_ptr = get_nio_buffer(env, framebuffers, &framebuffers_ref, &framebuffers_array);
	glDeleteFramebuffers((GLsizei)n, (const GLuint *)framebuffers_ptr);
	release_nio_buffer(env, framebuffers_ref, framebuffers_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteRenderbuffers__I_3II(JNIEnv *env, jclass clazz, jint n, jintArray renderbuffers, jint offset)
{
	jint *renderbuffers_base = renderbuffers ? (*env)->GetPrimitiveArrayCritical(env, renderbuffers, NULL) : NULL;
	glDeleteRenderbuffers((GLsizei)n, (const GLuint *)(renderbuffers_base ? renderbuffers_base + offset : NULL));
	if (renderbuffers_base)
		(*env)->ReleasePrimitiveArrayCritical(env, renderbuffers, renderbuffers_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteRenderbuffers__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject renderbuffers)
{
	jarray renderbuffers_ref;
	jbyte *renderbuffers_array;
	void *renderbuffers_ptr = get_nio_buffer(env, renderbuffers, &renderbuffers_ref, &renderbuffers_array);
	glDeleteRenderbuffers((GLsizei)n, (const GLuint *)renderbuffers_ptr);
	release_nio_buffer(env, renderbuffers_ref, renderbuffers_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteTextures__I_3II(JNIEnv *env, jclass clazz, jint n, jintArray textures, jint offset)
{
	jint *textures_base = textures ? (*env)->GetPrimitiveArrayCritical(env, textures, NULL) : NULL;
	glDeleteTextures((GLsizei)n, (const GLuint *)(textures_base ? textures_base + offset : NULL));
	if (textures_base)
		(*env)->ReleasePrimitiveArrayCritical(env, textures, textures_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDeleteTextures__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject textures)
{
	jarray textures_ref;
	jbyte *textures_array;
	void *textures_ptr = get_nio_buffer(env, textures, &textures_ref, &textures_array);
	glDeleteTextures((GLsizei)n, (const GLuint *)textures_ptr);
	release_nio_buffer(env, textures_ref, textures_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDepthFunc(JNIEnv *env, jclass clazz, jint func)
{
	glDepthFunc((GLenum)func);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDepthRangef(JNIEnv *env, jclass clazz, jfloat zNear, jfloat zFar)
{
	glDepthRangef((GLclampf)zNear, (GLclampf)zFar);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDetachShader(JNIEnv *env, jclass clazz, jint program, jint shader)
{
	glDetachShader((GLuint)program, (GLuint)shader);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDrawElements__IIII(JNIEnv *env, jclass clazz, jint mode, jint count, jint type, jint offset)
{
	glDrawElements((GLenum)mode, (GLsizei)count, (GLenum)type, (const GLvoid *)(intptr_t)offset);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glDrawElements__IIILjava_nio_Buffer_2(JNIEnv *env, jclass clazz, jint mode, jint count, jint type, jobject indices)
{
	jarray indices_ref;
	jbyte *indices_array;
	void *indices_ptr = get_nio_buffer(env, indices, &indices_ref, &indices_array);
	glDrawElements((GLenum)mode, (GLsizei)count, (GLenum)type, (const GLvoid *)indices_ptr);
	release_nio_buffer(env, indices_ref, indices_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glFinish(JNIEnv *env, jclass clazz)
{
	glFinish();
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glFramebufferRenderbuffer(JNIEnv *env, jclass clazz, jint target, jint attachment, jint renderbuffertarget, jint renderbuffer)
{
	glFramebufferRenderbuffer((GLenum)target, (GLenum)attachment, (GLenum)renderbuffertarget, (GLuint)renderbuffer);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenBuffers__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject buffers)
{
	jarray buffers_ref;
	jbyte *buffers_array;
	void *buffers_ptr = get_nio_buffer(env, buffers, &buffers_ref, &buffers_array);
	glGenBuffers((GLsizei)n, (GLuint *)buffers_ptr);
	release_nio_buffer(env, buffers_ref, buffers_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenFramebuffers__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject framebuffers)
{
	jarray framebuffers_ref;
	jbyte *framebuffers_array;
	void *framebuffers_ptr = get_nio_buffer(env, framebuffers, &framebuffers_ref, &framebuffers_array);
	glGenFramebuffers((GLsizei)n, (GLuint *)framebuffers_ptr);
	release_nio_buffer(env, framebuffers_ref, framebuffers_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenRenderbuffers__I_3II(JNIEnv *env, jclass clazz, jint n, jintArray renderbuffers, jint offset)
{
	jint *renderbuffers_base = renderbuffers ? (*env)->GetPrimitiveArrayCritical(env, renderbuffers, NULL) : NULL;
	glGenRenderbuffers((GLsizei)n, (GLuint *)(renderbuffers_base ? renderbuffers_base + offset : NULL));
	if (renderbuffers_base)
		(*env)->ReleasePrimitiveArrayCritical(env, renderbuffers, renderbuffers_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenRenderbuffers__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject renderbuffers)
{
	jarray renderbuffers_ref;
	jbyte *renderbuffers_array;
	void *renderbuffers_ptr = get_nio_buffer(env, renderbuffers, &renderbuffers_ref, &renderbuffers_array);
	glGenRenderbuffers((GLsizei)n, (GLuint *)renderbuffers_ptr);
	release_nio_buffer(env, renderbuffers_ref, renderbuffers_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGenTextures__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint n, jobject textures)
{
	jarray textures_ref;
	jbyte *textures_array;
	void *textures_ptr = get_nio_buffer(env, textures, &textures_ref, &textures_array);
	glGenTextures((GLsizei)n, (GLuint *)textures_ptr);
	release_nio_buffer(env, textures_ref, textures_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetAttachedShaders__II_3II_3II(JNIEnv *env, jclass clazz, jint program, jint maxcount, jintArray count, jint countOffset, jintArray shaders, jint shadersOffset)
{
	jint *count_base = count ? (*env)->GetPrimitiveArrayCritical(env, count, NULL) : NULL;
	jint *shaders_base = shaders ? (*env)->GetPrimitiveArrayCritical(env, shaders, NULL) : NULL;
	glGetAttachedShaders((GLuint)program, (GLsizei)maxcount, (GLsizei *)(count_base ? count_base + countOffset : NULL), (GLuint *)(shaders_base ? shaders_base + shadersOffset : NULL));
	if (shaders_base)
		(*env)->ReleasePrimitiveArrayCritical(env, shaders, shaders_base, 0);
	if (count_base)
		(*env)->ReleasePrimitiveArrayCritical(env, count, count_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetAttachedShaders__IILjava_nio_IntBuffer_2Ljava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint program, jint maxcount, jobject count, jobject shaders)
{
	jarray count_ref;
	jbyte *count_array;
	void *count_ptr = get_nio_buffer(env, count, &count_ref, &count_array);
	jarray shaders_ref;
	jbyte *shaders_array;
	void *shaders_ptr = get_nio_buffer(env, shaders, &shaders_ref, &shaders_array);
	glGetAttachedShaders((GLuint)program, (GLsizei)maxcount, (GLsizei *)count_ptr, (GLuint *)shaders_ptr);
	release_nio_buffer(env, shaders_ref, shaders_array);
	release_nio_buffer(env, count_ref, count_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetBooleanv__I_3ZI(JNIEnv *env, jclass clazz, jint pname, jbooleanArray params, jint offset)
{
	jboolean *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetBooleanv((GLenum)pname, (GLboolean *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetBooleanv__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetBooleanv((GLenum)pname, (GLboolean *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetBufferParameteriv__II_3II(JNIEnv *env, jclass clazz, jint target, jint pname, jintArray params, jint offset)
{
	jint *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetBufferParameteriv((GLenum)target, (GLenum)pname, (GLint *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetBufferParameteriv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint target, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetBufferParameteriv((GLenum)target, (GLenum)pname, (GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetFramebufferAttachmentParameteriv__III_3II(JNIEnv *env, jclass clazz, jint target, jint attachment, jint pname, jintArray params, jint offset)
{
	jint *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetFramebufferAttachmentParameteriv((GLenum)target, (GLenum)attachment, (GLenum)pname, (GLint *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetFramebufferAttachmentParameteriv__IIILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint target, jint attachment, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetFramebufferAttachmentParameteriv((GLenum)target, (GLenum)attachment, (GLenum)pname, (GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetIntegerv__ILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetIntegerv((GLenum)pname, (GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetRenderbufferParameteriv__II_3II(JNIEnv *env, jclass clazz, jint target, jint pname, jintArray params, jint offset)
{
	jint *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetRenderbufferParameteriv((GLenum)target, (GLenum)pname, (GLint *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetRenderbufferParameteriv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint target, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetRenderbufferParameteriv((GLenum)target, (GLenum)pname, (GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetShaderPrecisionFormat__II_3II_3II(JNIEnv *env, jclass clazz, jint shadertype, jint precisiontype, jintArray range, jint rangeOffset, jintArray precision, jint precisionOffset)
{
	jint *range_base = range ? (*env)->GetPrimitiveArrayCritical(env, range, NULL) : NULL;
	jint *precision_base = precision ? (*env)->GetPrimitiveArrayCritical(env, precision, NULL) : NULL;
	glGetShaderPrecisionFormat((GLenum)shadertype, (GLenum)precisiontype, (GLint *)(range_base ? range_base + rangeOffset : NULL), (GLint *)(precision_base ? precision_base + precisionOffset : NULL));
	if (precision_base)
		(*env)->ReleasePrimitiveArrayCritical(env, precision, precision_base, 0);
	if (range_base)
		(*env)->ReleasePrimitiveArrayCritical(env, range, range_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetShaderPrecisionFormat__IILjava_nio_IntBuffer_2Ljava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint shadertype, jint precisiontype, jobject range, jobject precision)
{
	jarray range_ref;
	jbyte *range_array;
	void *range_ptr = get_nio_buffer(env, range, &range_ref, &range_array);
	jarray precision_ref;
	jbyte *precision_array;
	void *precision_ptr = get_nio_buffer(env, precision, &precision_ref, &precision_array);
	glGetShaderPrecisionFormat((GLenum)shadertype, (GLenum)precisiontype, (GLint *)range_ptr, (GLint *)precision_ptr);
	release_nio_buffer(env, precision_ref, precision_array);
	release_nio_buffer(env, range_ref, range_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetShaderSource__II_3II_3BI(JNIEnv *env, jclass clazz, jint shader, jint bufsize, jintArray length, jint lengthOffset, jbyteArray source, jint sourceOffset)
{
	jint *length_base = length ? (*env)->GetPrimitiveArrayCritical(env, length, NULL) : NULL;
	jbyte *source_base = source ? (*env)->GetPrimitiveArrayCritical(env, source, NULL) : NULL;
	glGetShaderSource((GLuint)shader, (GLsizei)bufsize, (GLsizei *)(length_base ? length_base + lengthOffset : NULL), (char *)(source_base ? source_base + sourceOffset : NULL));
	if (source_base)
		(*env)->ReleasePrimitiveArrayCritical(env, source, source_base, 0);
	if (length_base)
		(*env)->ReleasePrimitiveArrayCritical(env, length, length_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetTexParameterfv__II_3FI(JNIEnv *env, jclass clazz, jint target, jint pname, jfloatArray params, jint offset)
{
	jfloat *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetTexParameterfv((GLenum)target, (GLenum)pname, (GLfloat *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetTexParameterfv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint target, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetTexParameterfv((GLenum)target, (GLenum)pname, (GLfloat *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetTexParameteriv__II_3II(JNIEnv *env, jclass clazz, jint target, jint pname, jintArray params, jint offset)
{
	jint *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetTexParameteriv((GLenum)target, (GLenum)pname, (GLint *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetTexParameteriv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint target, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetTexParameteriv((GLenum)target, (GLenum)pname, (GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetUniformfv__II_3FI(JNIEnv *env, jclass clazz, jint program, jint location, jfloatArray params, jint offset)
{
	jfloat *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetUniformfv((GLuint)program, (GLint)location, (GLfloat *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetUniformfv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint program, jint location, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetUniformfv((GLuint)program, (GLint)location, (GLfloat *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetUniformiv__II_3II(JNIEnv *env, jclass clazz, jint program, jint location, jintArray params, jint offset)
{
	jint *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetUniformiv((GLuint)program, (GLint)location, (GLint *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetUniformiv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint program, jint location, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetUniformiv((GLuint)program, (GLint)location, (GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetVertexAttribfv__II_3FI(JNIEnv *env, jclass clazz, jint index, jint pname, jfloatArray params, jint offset)
{
	jfloat *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetVertexAttribfv((GLuint)index, (GLenum)pname, (GLfloat *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetVertexAttribfv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint index, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetVertexAttribfv((GLuint)index, (GLenum)pname, (GLfloat *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetVertexAttribiv__II_3II(JNIEnv *env, jclass clazz, jint index, jint pname, jintArray params, jint offset)
{
	jint *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glGetVertexAttribiv((GLuint)index, (GLenum)pname, (GLint *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetVertexAttribiv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint index, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glGetVertexAttribiv((GLuint)index, (GLenum)pname, (GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glHint(JNIEnv *env, jclass clazz, jint target, jint mode)
{
	glHint((GLenum)target, (GLenum)mode);
}

JNIEXPORT jboolean JNICALL Java_android_opengl_GLES20_glIsBuffer(JNIEnv *env, jclass clazz, jint buffer)
{
	jboolean ret = (jboolean)glIsBuffer((GLuint)buffer);
	return ret;
}

JNIEXPORT jboolean JNICALL Java_android_opengl_GLES20_glIsEnabled(JNIEnv *env, jclass clazz, jint cap)
{
	jboolean ret = (jboolean)glIsEnabled((GLenum)cap);
	return ret;
}

JNIEXPORT jboolean JNICALL Java_android_opengl_GLES20_glIsFramebuffer(JNIEnv *env, jclass clazz, jint framebuffer)
{
	jboolean ret = (jboolean)glIsFramebuffer((GLuint)framebuffer);
	return ret;
}

JNIEXPORT jboolean JNICALL Java_android_opengl_GLES20_glIsProgram(JNIEnv *env, jclass clazz, jint program)
{
	jboolean ret = (jboolean)glIsProgram((GLuint)program);
	return ret;
}

JNIEXPORT jboolean JNICALL Java_android_opengl_GLES20_glIsRenderbuffer(JNIEnv *env, jclass clazz, jint renderbuffer)
{
	jboolean ret = (jboolean)glIsRenderbuffer((GLuint)renderbuffer);
	return ret;
}

JNIEXPORT jboolean JNICALL Java_android_opengl_GLES20_glIsShader(JNIEnv *env, jclass clazz, jint shader)
{
	jboolean ret = (jboolean)glIsShader((GLuint)shader);
	return ret;
}

JNIEXPORT jboolean JNICALL Java_android_opengl_GLES20_glIsTexture(JNIEnv *env, jclass clazz, jint texture)
{
	jboolean ret = (jboolean)glIsTexture((GLuint)texture);
	return ret;
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glPolygonOffset(JNIEnv *env, jclass clazz, jfloat factor, jfloat units)
{
	glPolygonOffset((GLfloat)factor, (GLfloat)units);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glReleaseShaderCompiler(JNIEnv *env, jclass clazz)
{
	glReleaseShaderCompiler();
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glRenderbufferStorage(JNIEnv *env, jclass clazz, jint target, jint internalformat, jint width, jint height)
{
	glRenderbufferStorage((GLenum)target, (GLenum)internalformat, (GLsizei)width, (GLsizei)height);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glSampleCoverage(JNIEnv *env, jclass clazz, jfloat value, jboolean invert)
{
	glSampleCoverage((GLclampf)value, (GLboolean)invert);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glScissor(JNIEnv *env, jclass clazz, jint x, jint y, jint width, jint height)
{
	glScissor((GLint)x, (GLint)y, (GLsizei)width, (GLsizei)height);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glShaderBinary__I_3IIILjava_nio_Buffer_2I(JNIEnv *env, jclass clazz, jint n, jintArray shaders, jint offset, jint binaryformat, jobject binary, jint length)
{
	jint *shaders_base = shaders ? (*env)->GetPrimitiveArrayCritical(env, shaders, NULL) : NULL;
	jarray binary_ref;
	jbyte *binary_array;
	void *binary_ptr = get_nio_buffer(env, binary, &binary_ref, &binary_array);
	glShaderBinary((GLsizei)n, (const GLuint *)(shaders_base ? shaders_base + offset : NULL), (GLenum)binaryformat, (const GLvoid *)binary_ptr, (GLsizei)length);
	release_nio_buffer(env, binary_ref, binary_array);
	if (shaders_base)
		(*env)->ReleasePrimitiveArrayCritical(env, shaders, shaders_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glShaderBinary__ILjava_nio_IntBuffer_2ILjava_nio_Buffer_2I(JNIEnv *env, jclass clazz, jint n, jobject shaders, jint binaryformat, jobject binary, jint length)
{
	jarray shaders_ref;
	jbyte *shaders_array;
	void *shaders_ptr = get_nio_buffer(env, shaders, &shaders_ref, &shaders_array);
	jarray binary_ref;
	jbyte *binary_array;
	void *binary_ptr = get_nio_buffer(env, binary, &binary_ref, &binary_array);
	glShaderBinary((GLsizei)n, (const GLuint *)shaders_ptr, (GLenum)binaryformat, (const GLvoid *)binary_ptr, (GLsizei)length);
	release_nio_buffer(env, binary_ref, binary_array);
	release_nio_buffer(env, shaders_ref, shaders_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glStencilFunc(JNIEnv *env, jclass clazz, jint func, jint ref, jint mask)
{
	glStencilFunc((GLenum)func, (GLint)ref, (GLuint)mask);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glStencilFuncSeparate(JNIEnv *env, jclass clazz, jint face, jint func, jint ref, jint mask)
{
	glStencilFuncSeparate((GLenum)face, (GLenum)func, (GLint)ref, (GLuint)mask);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glStencilMask(JNIEnv *env, jclass clazz, jint mask)
{
	glStencilMask((GLuint)mask);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glStencilMaskSeparate(JNIEnv *env, jclass clazz, jint face, jint mask)
{
	glStencilMaskSeparate((GLenum)face, (GLuint)mask);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glStencilOp(JNIEnv *env, jclass clazz, jint fail, jint zfail, jint zpass)
{
	glStencilOp((GLenum)fail, (GLenum)zfail, (GLenum)zpass);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glStencilOpSeparate(JNIEnv *env, jclass clazz, jint face, jint fail, jint zfail, jint zpass)
{
	glStencilOpSeparate((GLenum)face, (GLenum)fail, (GLenum)zfail, (GLenum)zpass);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexParameterfv__II_3FI(JNIEnv *env, jclass clazz, jint target, jint pname, jfloatArray params, jint offset)
{
	jfloat *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glTexParameterfv((GLenum)target, (GLenum)pname, (const GLfloat *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexParameterfv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint target, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glTexParameterfv((GLenum)target, (GLenum)pname, (const GLfloat *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexParameteriv__II_3II(JNIEnv *env, jclass clazz, jint target, jint pname, jintArray params, jint offset)
{
	jint *params_base = params ? (*env)->GetPrimitiveArrayCritical(env, params, NULL) : NULL;
	glTexParameteriv((GLenum)target, (GLenum)pname, (const GLint *)(params_base ? params_base + offset : NULL));
	if (params_base)
		(*env)->ReleasePrimitiveArrayCritical(env, params, params_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glTexParameteriv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint target, jint pname, jobject params)
{
	jarray params_ref;
	jbyte *params_array;
	void *params_ptr = get_nio_buffer(env, params, &params_ref, &params_array);
	glTexParameteriv((GLenum)target, (GLenum)pname, (const GLint *)params_ptr);
	release_nio_buffer(env, params_ref, params_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform1f(JNIEnv *env, jclass clazz, jint location, jfloat x)
{
	glUniform1f((GLint)location, (GLfloat)x);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform1fv__II_3FI(JNIEnv *env, jclass clazz, jint location, jint count, jfloatArray v, jint offset)
{
	jfloat *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform1fv((GLint)location, (GLsizei)count, (const GLfloat *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform1fv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform1fv((GLint)location, (GLsizei)count, (const GLfloat *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform1iv__II_3II(JNIEnv *env, jclass clazz, jint location, jint count, jintArray v, jint offset)
{
	jint *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform1iv((GLint)location, (GLsizei)count, (const GLint *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform1iv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform1iv((GLint)location, (GLsizei)count, (const GLint *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform2f(JNIEnv *env, jclass clazz, jint location, jfloat x, jfloat y)
{
	glUniform2f((GLint)location, (GLfloat)x, (GLfloat)y);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform2fv__II_3FI(JNIEnv *env, jclass clazz, jint location, jint count, jfloatArray v, jint offset)
{
	jfloat *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform2fv((GLint)location, (GLsizei)count, (const GLfloat *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform2fv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform2fv((GLint)location, (GLsizei)count, (const GLfloat *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform2i(JNIEnv *env, jclass clazz, jint location, jint x, jint y)
{
	glUniform2i((GLint)location, (GLint)x, (GLint)y);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform2iv__II_3II(JNIEnv *env, jclass clazz, jint location, jint count, jintArray v, jint offset)
{
	jint *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform2iv((GLint)location, (GLsizei)count, (const GLint *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform2iv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform2iv((GLint)location, (GLsizei)count, (const GLint *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform3f(JNIEnv *env, jclass clazz, jint location, jfloat x, jfloat y, jfloat z)
{
	glUniform3f((GLint)location, (GLfloat)x, (GLfloat)y, (GLfloat)z);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform3fv__II_3FI(JNIEnv *env, jclass clazz, jint location, jint count, jfloatArray v, jint offset)
{
	jfloat *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform3fv((GLint)location, (GLsizei)count, (const GLfloat *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform3fv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform3fv((GLint)location, (GLsizei)count, (const GLfloat *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform3i(JNIEnv *env, jclass clazz, jint location, jint x, jint y, jint z)
{
	glUniform3i((GLint)location, (GLint)x, (GLint)y, (GLint)z);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform3iv__II_3II(JNIEnv *env, jclass clazz, jint location, jint count, jintArray v, jint offset)
{
	jint *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform3iv((GLint)location, (GLsizei)count, (const GLint *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform3iv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform3iv((GLint)location, (GLsizei)count, (const GLint *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform4fv__II_3FI(JNIEnv *env, jclass clazz, jint location, jint count, jfloatArray v, jint offset)
{
	jfloat *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform4fv((GLint)location, (GLsizei)count, (const GLfloat *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform4fv__IILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform4fv((GLint)location, (GLsizei)count, (const GLfloat *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform4i(JNIEnv *env, jclass clazz, jint location, jint x, jint y, jint z, jint w)
{
	glUniform4i((GLint)location, (GLint)x, (GLint)y, (GLint)z, (GLint)w);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform4iv__II_3II(JNIEnv *env, jclass clazz, jint location, jint count, jintArray v, jint offset)
{
	jint *v_base = v ? (*env)->GetPrimitiveArrayCritical(env, v, NULL) : NULL;
	glUniform4iv((GLint)location, (GLsizei)count, (const GLint *)(v_base ? v_base + offset : NULL));
	if (v_base)
		(*env)->ReleasePrimitiveArrayCritical(env, v, v_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniform4iv__IILjava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jobject v)
{
	jarray v_ref;
	jbyte *v_array;
	void *v_ptr = get_nio_buffer(env, v, &v_ref, &v_array);
	glUniform4iv((GLint)location, (GLsizei)count, (const GLint *)v_ptr);
	release_nio_buffer(env, v_ref, v_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniformMatrix2fv__IIZ_3FI(JNIEnv *env, jclass clazz, jint location, jint count, jboolean transpose, jfloatArray value, jint offset)
{
	jfloat *value_base = value ? (*env)->GetPrimitiveArrayCritical(env, value, NULL) : NULL;
	glUniformMatrix2fv((GLint)location, (GLsizei)count, (GLboolean)transpose, (const GLfloat *)(value_base ? value_base + offset : NULL));
	if (value_base)
		(*env)->ReleasePrimitiveArrayCritical(env, value, value_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniformMatrix2fv__IIZLjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jboolean transpose, jobject value)
{
	jarray value_ref;
	jbyte *value_array;
	void *value_ptr = get_nio_buffer(env, value, &value_ref, &value_array);
	glUniformMatrix2fv((GLint)location, (GLsizei)count, (GLboolean)transpose, (const GLfloat *)value_ptr);
	release_nio_buffer(env, value_ref, value_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniformMatrix3fv__IIZ_3FI(JNIEnv *env, jclass clazz, jint location, jint count, jboolean transpose, jfloatArray value, jint offset)
{
	jfloat *value_base = value ? (*env)->GetPrimitiveArrayCritical(env, value, NULL) : NULL;
	glUniformMatrix3fv((GLint)location, (GLsizei)count, (GLboolean)transpose, (const GLfloat *)(value_base ? value_base + offset : NULL));
	if (value_base)
		(*env)->ReleasePrimitiveArrayCritical(env, value, value_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniformMatrix3fv__IIZLjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jboolean transpose, jobject value)
{
	jarray value_ref;
	jbyte *value_array;
	void *value_ptr = get_nio_buffer(env, value, &value_ref, &value_array);
	glUniformMatrix3fv((GLint)location, (GLsizei)count, (GLboolean)transpose, (const GLfloat *)value_ptr);
	release_nio_buffer(env, value_ref, value_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glUniformMatrix4fv__IIZLjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint location, jint count, jboolean transpose, jobject value)
{
	jarray value_ref;
	jbyte *value_array;
	void *value_ptr = get_nio_buffer(env, value, &value_ref, &value_array);
	glUniformMatrix4fv((GLint)location, (GLsizei)count, (GLboolean)transpose, (const GLfloat *)value_ptr);
	release_nio_buffer(env, value_ref, value_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glValidateProgram(JNIEnv *env, jclass clazz, jint program)
{
	glValidateProgram((GLuint)program);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib1f(JNIEnv *env, jclass clazz, jint indx, jfloat x)
{
	glVertexAttrib1f((GLuint)indx, (GLfloat)x);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib1fv__I_3FI(JNIEnv *env, jclass clazz, jint indx, jfloatArray values, jint offset)
{
	jfloat *values_base = values ? (*env)->GetPrimitiveArrayCritical(env, values, NULL) : NULL;
	glVertexAttrib1fv((GLuint)indx, (const GLfloat *)(values_base ? values_base + offset : NULL));
	if (values_base)
		(*env)->ReleasePrimitiveArrayCritical(env, values, values_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib1fv__ILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint indx, jobject values)
{
	jarray values_ref;
	jbyte *values_array;
	void *values_ptr = get_nio_buffer(env, values, &values_ref, &values_array);
	glVertexAttrib1fv((GLuint)indx, (const GLfloat *)values_ptr);
	release_nio_buffer(env, values_ref, values_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib2f(JNIEnv *env, jclass clazz, jint indx, jfloat x, jfloat y)
{
	glVertexAttrib2f((GLuint)indx, (GLfloat)x, (GLfloat)y);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib2fv__I_3FI(JNIEnv *env, jclass clazz, jint indx, jfloatArray values, jint offset)
{
	jfloat *values_base = values ? (*env)->GetPrimitiveArrayCritical(env, values, NULL) : NULL;
	glVertexAttrib2fv((GLuint)indx, (const GLfloat *)(values_base ? values_base + offset : NULL));
	if (values_base)
		(*env)->ReleasePrimitiveArrayCritical(env, values, values_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib2fv__ILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint indx, jobject values)
{
	jarray values_ref;
	jbyte *values_array;
	void *values_ptr = get_nio_buffer(env, values, &values_ref, &values_array);
	glVertexAttrib2fv((GLuint)indx, (const GLfloat *)values_ptr);
	release_nio_buffer(env, values_ref, values_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib3f(JNIEnv *env, jclass clazz, jint indx, jfloat x, jfloat y, jfloat z)
{
	glVertexAttrib3f((GLuint)indx, (GLfloat)x, (GLfloat)y, (GLfloat)z);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib3fv__I_3FI(JNIEnv *env, jclass clazz, jint indx, jfloatArray values, jint offset)
{
	jfloat *values_base = values ? (*env)->GetPrimitiveArrayCritical(env, values, NULL) : NULL;
	glVertexAttrib3fv((GLuint)indx, (const GLfloat *)(values_base ? values_base + offset : NULL));
	if (values_base)
		(*env)->ReleasePrimitiveArrayCritical(env, values, values_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib3fv__ILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint indx, jobject values)
{
	jarray values_ref;
	jbyte *values_array;
	void *values_ptr = get_nio_buffer(env, values, &values_ref, &values_array);
	glVertexAttrib3fv((GLuint)indx, (const GLfloat *)values_ptr);
	release_nio_buffer(env, values_ref, values_array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib4f(JNIEnv *env, jclass clazz, jint indx, jfloat x, jfloat y, jfloat z, jfloat w)
{
	glVertexAttrib4f((GLuint)indx, (GLfloat)x, (GLfloat)y, (GLfloat)z, (GLfloat)w);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib4fv__I_3FI(JNIEnv *env, jclass clazz, jint indx, jfloatArray values, jint offset)
{
	jfloat *values_base = values ? (*env)->GetPrimitiveArrayCritical(env, values, NULL) : NULL;
	glVertexAttrib4fv((GLuint)indx, (const GLfloat *)(values_base ? values_base + offset : NULL));
	if (values_base)
		(*env)->ReleasePrimitiveArrayCritical(env, values, values_base, 0);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glVertexAttrib4fv__ILjava_nio_FloatBuffer_2(JNIEnv *env, jclass clazz, jint indx, jobject values)
{
	jarray values_ref;
	jbyte *values_array;
	void *values_ptr = get_nio_buffer(env, values, &values_ref, &values_array);
	glVertexAttrib4fv((GLuint)indx, (const GLfloat *)values_ptr);
	release_nio_buffer(env, values_ref, values_array);
}

static jstring gles20_active_name(JNIEnv *env, int uniform, jint program, jint index, GLint *size, GLenum *type)
{
	GLint max_length = 0;
	glGetProgramiv((GLuint)program, uniform ? GL_ACTIVE_UNIFORM_MAX_LENGTH : GL_ACTIVE_ATTRIBUTE_MAX_LENGTH, &max_length);
	if (max_length <= 0)
		max_length = 256;
	char *name = calloc(max_length + 1, 1);
	GLsizei length = 0;
	if (uniform)
		glGetActiveUniform((GLuint)program, (GLuint)index, max_length, &length, size, type, name);
	else
		glGetActiveAttrib((GLuint)program, (GLuint)index, max_length, &length, size, type, name);
	jstring result = _JSTRING(name);
	free(name);
	return result;
}

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetActiveAttrib__II_3II_3II(JNIEnv *env, jclass clazz, jint program, jint index, jintArray size, jint sizeOffset, jintArray type, jint typeOffset)
{
	GLint s = 0;
	GLenum t = 0;
	jstring result = gles20_active_name(env, 0, program, index, &s, &t);
	jint ts = (jint)t;
	if (size)
		(*env)->SetIntArrayRegion(env, size, sizeOffset, 1, &s);
	if (type)
		(*env)->SetIntArrayRegion(env, type, typeOffset, 1, &ts);
	return result;
}

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetActiveAttrib__IILjava_nio_IntBuffer_2Ljava_nio_IntBuffer_2(JNIEnv *env, jclass clazz, jint program, jint index, jobject size, jobject type)
{
	jarray size_ref, type_ref;
	jbyte *size_array, *type_array;
	GLint s = 0;
	GLenum t = 0;
	jstring result = gles20_active_name(env, 0, program, index, &s, &t);
	GLint *size_ptr = get_nio_buffer(env, size, &size_ref, &size_array);
	if (size_ptr)
		*size_ptr = s;
	release_nio_buffer(env, size_ref, size_array);
	GLint *type_ptr = get_nio_buffer(env, type, &type_ref, &type_array);
	if (type_ptr)
		*type_ptr = (GLint)t;
	release_nio_buffer(env, type_ref, type_array);
	return result;
}

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetActiveUniform__II_3II_3II(JNIEnv *env, jclass clazz, jint program, jint index, jintArray size, jint sizeOffset, jintArray type, jint typeOffset)
{
	GLint s = 0;
	GLenum t = 0;
	jstring result = gles20_active_name(env, 1, program, index, &s, &t);
	jint ts = (jint)t;
	if (size)
		(*env)->SetIntArrayRegion(env, size, sizeOffset, 1, &s);
	if (type)
		(*env)->SetIntArrayRegion(env, type, typeOffset, 1, &ts);
	return result;
}

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetProgramInfoLog(JNIEnv *env, jclass clazz, jint program)
{
	GLint length = 0;
	glGetProgramiv((GLuint)program, GL_INFO_LOG_LENGTH, &length);
	char *log = calloc(length + 1, 1);
	if (length > 0)
		glGetProgramInfoLog((GLuint)program, length, NULL, log);
	jstring result = _JSTRING(log);
	free(log);
	return result;
}

JNIEXPORT jstring JNICALL Java_android_opengl_GLES20_glGetShaderSource__I(JNIEnv *env, jclass clazz, jint shader)
{
	GLint length = 0;
	glGetShaderiv((GLuint)shader, GL_SHADER_SOURCE_LENGTH, &length);
	char *source = calloc(length + 1, 1);
	if (length > 0)
		glGetShaderSource((GLuint)shader, length, NULL, source);
	jstring result = _JSTRING(source);
	free(source);
	return result;
}

/* AOSP's overloads with a single byte for the name: there is nowhere to write a name to, so only
 * the length, size and type are returned */
static void gles20_active_info(JNIEnv *env, int uniform, jint program, jint index, jobject length, jobject size, jobject type)
{
	GLint s = 0;
	GLenum t = 0;
	gles20_active_name(env, uniform, program, index, &s, &t);
	jarray ref;
	jbyte *array;
	GLint *ptr = get_nio_buffer(env, length, &ref, &array);
	if (ptr)
		*ptr = 0;
	release_nio_buffer(env, ref, array);
	ptr = get_nio_buffer(env, size, &ref, &array);
	if (ptr)
		*ptr = s;
	release_nio_buffer(env, ref, array);
	ptr = get_nio_buffer(env, type, &ref, &array);
	if (ptr)
		*ptr = (GLint)t;
	release_nio_buffer(env, ref, array);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetActiveAttrib__IIILjava_nio_IntBuffer_2Ljava_nio_IntBuffer_2Ljava_nio_IntBuffer_2B(JNIEnv *env, jclass clazz, jint program, jint index, jint bufsize, jobject length, jobject size, jobject type, jbyte name)
{
	gles20_active_info(env, 0, program, index, length, size, type);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetActiveUniform__IIILjava_nio_IntBuffer_2Ljava_nio_IntBuffer_2Ljava_nio_IntBuffer_2B(JNIEnv *env, jclass clazz, jint program, jint index, jint bufsize, jobject length, jobject size, jobject type, jbyte name)
{
	gles20_active_info(env, 1, program, index, length, size, type);
}

JNIEXPORT void JNICALL Java_android_opengl_GLES20_glGetShaderSource__IILjava_nio_IntBuffer_2B(JNIEnv *env, jclass clazz, jint shader, jint bufsize, jobject length, jbyte source)
{
	jarray ref;
	jbyte *array;
	GLint *ptr = get_nio_buffer(env, length, &ref, &array);
	if (ptr)
		*ptr = 0;
	release_nio_buffer(env, ref, array);
}
