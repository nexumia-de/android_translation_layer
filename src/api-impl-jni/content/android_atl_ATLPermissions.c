/* de.nexumia.atl.Permissions of the host's installer service, see ATLPermissions.java */

#include <gio/gio.h>

#include "../defines.h"
#include "../util.h"

#include "../generated_headers/android_atl_ATLPermissions.h"
#include "atl_permissions.h"

/* "yes", "no" or "ask" from the service, NULL if it cannot be reached; Request waits for the user */
static char *call_service(const char *method, const char *permission)
{
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return NULL;
	GError *err = NULL;
	GVariant *reply = g_dbus_connection_call_sync(bus, "de.nexumia.atl.Permissions", "/de/nexumia/atl/Permissions",
	                                              "de.nexumia.atl.Permissions", method, g_variant_new("(s)", permission),
	                                              G_VARIANT_TYPE("(s)"), G_DBUS_CALL_FLAGS_NONE,
	                                              strcmp(method, "Request") ? -1 : G_MAXINT, NULL, &err);
	char *answer = NULL;
	if (reply) {
		g_variant_get(reply, "(s)", &answer);
		g_variant_unref(reply);
	} else {
		fprintf(stderr, "ATLPermissions: %s %s: %s\n", method, permission, err->message);
		g_error_free(err);
	}
	g_object_unref(bus);
	return answer;
}

gboolean atl_permission_granted(const char *permission)
{
	if (!g_file_test("/.flatpak-info", G_FILE_TEST_EXISTS))
		return FALSE;
	char *answer = call_service("Check", permission);
	gboolean yes = answer && !strcmp(answer, "yes");
	g_free(answer);
	return yes;
}

JNIEXPORT jstring JNICALL Java_android_atl_ATLPermissions_nativeCall(JNIEnv *env, jclass clazz, jstring method_jstr, jstring permission_jstr)
{
	const char *method = (*env)->GetStringUTFChars(env, method_jstr, NULL);
	const char *permission = (*env)->GetStringUTFChars(env, permission_jstr, NULL);
	char *answer = call_service(method, permission);
	(*env)->ReleaseStringUTFChars(env, method_jstr, method);
	(*env)->ReleaseStringUTFChars(env, permission_jstr, permission);
	jstring result = answer ? (*env)->NewStringUTF(env, answer) : NULL;
	g_free(answer);
	return result;
}

JNIEXPORT jstring JNICALL Java_android_atl_ATLPermissions_nativeReview(JNIEnv *env, jclass clazz)
{
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return NULL;
	GError *err = NULL;
	/* waits for the user */
	GVariant *reply = g_dbus_connection_call_sync(bus, "de.nexumia.atl.Permissions", "/de/nexumia/atl/Permissions",
	                                              "de.nexumia.atl.Permissions", "Review", NULL, G_VARIANT_TYPE("(a{ss})"),
	                                              G_DBUS_CALL_FLAGS_NONE, G_MAXINT, NULL, &err);
	g_object_unref(bus);
	if (!reply) {
		fprintf(stderr, "ATLPermissions: Review: %s\n", err->message);
		g_error_free(err);
		return NULL;
	}
	GString *answers = g_string_new("");
	GVariantIter *iter;
	const char *permission, *answer;
	g_variant_get(reply, "(a{&s&s})", &iter);
	while (g_variant_iter_next(iter, "{&s&s}", &permission, &answer))
		g_string_append_printf(answers, "%s%s=%s", answers->len ? ";" : "", permission, answer);
	g_variant_iter_free(iter);
	g_variant_unref(reply);
	jstring result = (*env)->NewStringUTF(env, answers->str);
	g_string_free(answers, TRUE);
	return result;
}

static void add(GPtrArray *flat, char *s)
{
	g_ptr_array_add(flat, s);
}

static void add_values(GPtrArray *flat, const char *kind, GVariantIter *values)
{
	guint32 type;
	const char *value, *label;
	while (g_variant_iter_next(values, "(u&s&s)", &type, &value, &label)) {
		add(flat, g_strdup(kind));
		add(flat, g_strdup_printf("%u", type));
		add(flat, g_strdup(value));
		add(flat, g_strdup(label));
	}
}

/* Contact Scopes: the service's ScopedContacts, flat for ATLContactsProvider; NULL if unreachable */
JNIEXPORT jobjectArray JNICALL Java_android_atl_ATLPermissions_nativeScopedContacts(JNIEnv *env, jclass clazz)
{
	GDBusConnection *bus = g_bus_get_sync(G_BUS_TYPE_SESSION, NULL, NULL);
	if (!bus)
		return NULL;
	GError *err = NULL;
	GVariant *reply = g_dbus_connection_call_sync(bus, "de.nexumia.atl.Permissions", "/de/nexumia/atl/Permissions",
	                                              "de.nexumia.atl.Permissions", "ScopedContacts", NULL,
	                                              G_VARIANT_TYPE("(a(xsssa(uss)a(uss)))"), G_DBUS_CALL_FLAGS_NONE, 30000, NULL, &err);
	g_object_unref(bus);
	if (!reply) {
		fprintf(stderr, "ATLPermissions: ScopedContacts: %s\n", err->message);
		g_error_free(err);
		return NULL;
	}
	GPtrArray *flat = g_ptr_array_new_with_free_func(g_free);
	GVariantIter *contacts, *phones, *emails;
	gint64 id;
	const char *name, *given, *family;
	g_variant_get(reply, "(a(xsssa(uss)a(uss)))", &contacts);
	while (g_variant_iter_next(contacts, "(x&s&s&sa(uss)a(uss))", &id, &name, &given, &family, &phones, &emails)) {
		add(flat, g_strdup("C"));
		add(flat, g_strdup_printf("%" G_GINT64_FORMAT, id));
		add(flat, g_strdup(name));
		add(flat, g_strdup(given));
		add(flat, g_strdup(family));
		add_values(flat, "P", phones);
		add_values(flat, "E", emails);
		g_variant_iter_free(phones);
		g_variant_iter_free(emails);
	}
	g_variant_iter_free(contacts);
	g_variant_unref(reply);
	jobjectArray result = (*env)->NewObjectArray(env, flat->len, (*env)->FindClass(env, "java/lang/String"), NULL);
	for (guint i = 0; i < flat->len; i++) {
		jstring s = (*env)->NewStringUTF(env, g_ptr_array_index(flat, i));
		(*env)->SetObjectArrayElement(env, result, i, s);
		(*env)->DeleteLocalRef(env, s);
	}
	g_ptr_array_unref(flat);
	return result;
}
