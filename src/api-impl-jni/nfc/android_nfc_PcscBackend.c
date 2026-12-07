/*
 * PC/SC backend for android.nfc (android.nfc.PcscBackend).
 *
 * Android apps reach NFC tags through NfcAdapter, Tag and IsoDep. On Linux the
 * standard way to talk to a contactless card is PC/SC: pcscd owns the readers
 * (USB readers through CCID, a phone's kernel NFC chip through an IFD handler
 * such as ifdnlnfc) and apps use libpcsclite. A Flatpak reaches pcscd with
 * --socket=pcsc.
 *
 * libpcsclite is loaded at run time, so ATL runs without it; NfcAdapter then
 * reports no NFC hardware, as Android does on a phone without NFC.
 */

#include <dlfcn.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "../defines.h"
#include "../util.h"
#include "../generated_headers/android_nfc_PcscBackend.h"

/* the parts of <PCSC/winscard.h> used here; types as in pcsc-lite on Linux */
typedef long LONG;
typedef unsigned long DWORD;
typedef long SCARDCONTEXT;
typedef long SCARDHANDLE;

typedef struct {
	const char *szReader;
	void *pvUserData;
	DWORD dwCurrentState;
	DWORD dwEventState;
	DWORD cbAtr;
	unsigned char rgbAtr[33];
} SCARD_READERSTATE;

typedef struct {
	unsigned long dwProtocol;
	unsigned long cbPciLength;
} SCARD_IO_REQUEST;

#define SCARD_S_SUCCESS 0x00000000
#define SCARD_E_TIMEOUT ((LONG)0x8010000A)
#define SCARD_E_NO_SMARTCARD ((LONG)0x8010000C)
#define SCARD_E_NO_READERS_AVAILABLE ((LONG)0x8010002E)
#define SCARD_W_UNRESPONSIVE_CARD ((LONG)0x80100066)
#define SCARD_W_UNPOWERED_CARD ((LONG)0x80100067)
#define SCARD_W_RESET_CARD ((LONG)0x80100068)
#define SCARD_W_REMOVED_CARD ((LONG)0x80100069)
#define SCARD_SCOPE_SYSTEM 0x0002
#define SCARD_SHARE_SHARED 0x0002
#define SCARD_PROTOCOL_T0 0x0001
#define SCARD_PROTOCOL_T1 0x0002
#define SCARD_LEAVE_CARD 0x0000
#define SCARD_STATE_UNAWARE 0x0000
#define SCARD_STATE_PRESENT 0x0020
#define SCARD_STATE_MUTE 0x0200
#define MAX_READERS 8
#define MAX_APDU_RESPONSE (65536 + 2)

static struct {
	LONG (*EstablishContext)(DWORD, const void *, const void *, SCARDCONTEXT *);
	LONG (*ReleaseContext)(SCARDCONTEXT);
	LONG (*ListReaders)(SCARDCONTEXT, const char *, char *, DWORD *);
	LONG (*GetStatusChange)(SCARDCONTEXT, DWORD, SCARD_READERSTATE *, DWORD);
	LONG (*Connect)(SCARDCONTEXT, const char *, DWORD, DWORD, SCARDHANDLE *, DWORD *);
	LONG (*Disconnect)(SCARDHANDLE, DWORD);
	LONG (*Transmit)(SCARDHANDLE, const SCARD_IO_REQUEST *, const unsigned char *, DWORD, SCARD_IO_REQUEST *, unsigned char *, DWORD *);
} pcsc;

static bool load_pcsclite(void)
{
	static int loaded = -1;
	if (loaded != -1)
		return loaded;
	loaded = 0;
	void *lib = dlopen("libpcsclite.so.1", RTLD_NOW | RTLD_LOCAL);
	if (!lib)
		return false;
	pcsc.EstablishContext = dlsym(lib, "SCardEstablishContext");
	pcsc.ReleaseContext = dlsym(lib, "SCardReleaseContext");
	pcsc.ListReaders = dlsym(lib, "SCardListReaders");
	pcsc.GetStatusChange = dlsym(lib, "SCardGetStatusChange");
	pcsc.Connect = dlsym(lib, "SCardConnect");
	pcsc.Disconnect = dlsym(lib, "SCardDisconnect");
	pcsc.Transmit = dlsym(lib, "SCardTransmit");
	loaded = pcsc.EstablishContext && pcsc.ReleaseContext && pcsc.ListReaders && pcsc.GetStatusChange &&
	         pcsc.Connect && pcsc.Disconnect && pcsc.Transmit;
	return loaded;
}

/* card gone or reset: the Java side throws TagLostException instead of IOException */
static bool is_tag_lost(LONG err)
{
	return err == SCARD_W_REMOVED_CARD || err == SCARD_W_RESET_CARD || err == SCARD_E_NO_SMARTCARD ||
	       err == SCARD_W_UNPOWERED_CARD || err == SCARD_W_UNRESPONSIVE_CARD;
}

static void throw_io(JNIEnv *env, LONG err, const char *what)
{
	char message[96];
	snprintf(message, sizeof(message), "%s: PC/SC error 0x%08lx", what, (unsigned long)err);
	jclass class = (*env)->FindClass(env, is_tag_lost(err) ? "android/nfc/TagLostException" : "java/io/IOException");
	(*env)->ThrowNew(env, class, message);
}

JNIEXPORT jlong JNICALL Java_android_nfc_PcscBackend_nativeEstablishContext(JNIEnv *env, jclass clazz)
{
	SCARDCONTEXT context;
	if (!load_pcsclite() || pcsc.EstablishContext(SCARD_SCOPE_SYSTEM, NULL, NULL, &context) != SCARD_S_SUCCESS)
		return 0;
	return context;
}

JNIEXPORT void JNICALL Java_android_nfc_PcscBackend_nativeReleaseContext(JNIEnv *env, jclass clazz, jlong context)
{
	if (context)
		pcsc.ReleaseContext(context);
}

/* the readers pcscd knows, or an empty array */
JNIEXPORT jobjectArray JNICALL Java_android_nfc_PcscBackend_nativeListReaders(JNIEnv *env, jclass clazz, jlong context)
{
	jclass string_class = (*env)->FindClass(env, "java/lang/String");
	char buffer[4096];
	DWORD length = sizeof(buffer);
	int count = 0;
	if (pcsc.ListReaders(context, NULL, buffer, &length) == SCARD_S_SUCCESS)
		for (char *name = buffer; *name && name < buffer + length; name += strlen(name) + 1)
			count++;
	jobjectArray result = (*env)->NewObjectArray(env, count, string_class, NULL);
	int i = 0;
	for (char *name = buffer; i < count; name += strlen(name) + 1)
		(*env)->SetObjectArrayElement(env, result, i++, _JSTRING(name));
	return result;
}

/* ATR of the card in the reader, or null when there is none (or it does not answer) */
JNIEXPORT jbyteArray JNICALL Java_android_nfc_PcscBackend_nativeCardAtr(JNIEnv *env, jclass clazz, jlong context, jstring reader)
{
	const char *name = _CSTRING(reader);
	SCARD_READERSTATE state = {.szReader = name, .dwCurrentState = SCARD_STATE_UNAWARE};
	LONG err = pcsc.GetStatusChange(context, 0, &state, 1);
	(*env)->ReleaseStringUTFChars(env, reader, name);
	if (err != SCARD_S_SUCCESS || !(state.dwEventState & SCARD_STATE_PRESENT) || (state.dwEventState & SCARD_STATE_MUTE))
		return NULL;
	jbyteArray atr = (*env)->NewByteArray(env, state.cbAtr);
	(*env)->SetByteArrayRegion(env, atr, 0, state.cbAtr, (jbyte *)state.rgbAtr);
	return atr;
}

/* returns {handle, protocol} */
JNIEXPORT jlongArray JNICALL Java_android_nfc_PcscBackend_nativeConnect(JNIEnv *env, jclass clazz, jlong context, jstring reader)
{
	const char *name = _CSTRING(reader);
	SCARDHANDLE card;
	DWORD protocol;
	LONG err = pcsc.Connect(context, name, SCARD_SHARE_SHARED, SCARD_PROTOCOL_T1 | SCARD_PROTOCOL_T0, &card, &protocol);
	(*env)->ReleaseStringUTFChars(env, reader, name);
	if (err != SCARD_S_SUCCESS) {
		throw_io(env, err, "connect");
		return NULL;
	}
	jlong values[2] = {card, protocol};
	jlongArray result = (*env)->NewLongArray(env, 2);
	(*env)->SetLongArrayRegion(env, result, 0, 2, values);
	return result;
}

JNIEXPORT void JNICALL Java_android_nfc_PcscBackend_nativeDisconnect(JNIEnv *env, jclass clazz, jlong card)
{
	pcsc.Disconnect(card, SCARD_LEAVE_CARD);
}

JNIEXPORT jbyteArray JNICALL Java_android_nfc_PcscBackend_nativeTransmit(JNIEnv *env, jclass clazz, jlong card, jlong protocol, jbyteArray command)
{
	jsize command_length = (*env)->GetArrayLength(env, command);
	jbyte *command_bytes = (*env)->GetByteArrayElements(env, command, NULL);
	unsigned char *response = malloc(MAX_APDU_RESPONSE);
	DWORD response_length = MAX_APDU_RESPONSE;
	SCARD_IO_REQUEST pci = {.dwProtocol = protocol, .cbPciLength = sizeof(SCARD_IO_REQUEST)};
	LONG err = pcsc.Transmit(card, &pci, (unsigned char *)command_bytes, command_length, NULL, response, &response_length);
	(*env)->ReleaseByteArrayElements(env, command, command_bytes, JNI_ABORT);
	jbyteArray result = NULL;
	if (err == SCARD_S_SUCCESS) {
		result = (*env)->NewByteArray(env, response_length);
		(*env)->SetByteArrayRegion(env, result, 0, response_length, (jbyte *)response);
	} else {
		throw_io(env, err, "transceive");
	}
	free(response);
	return result;
}
