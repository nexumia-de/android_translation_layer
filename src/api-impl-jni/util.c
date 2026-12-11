#include <dlfcn.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include <gtk/gtk.h>
#include <pango/pangofc-fontmap.h>

#include "src/api-impl-jni/defines.h"
#include "util.h"
#include "widgets/WrapperWidget.h"
#include "widgets/atl_rotate_box.h"

const char *attribute_set_get_string(JNIEnv *env, jobject attrs, char *attribute, char *schema)
{
	if (!attrs)
		return NULL;

	if (!schema)
		schema = "http://schemas.android.com/apk/res/android";

	jstring string = J__AttributeSet__getAttributeValue(env, attrs, _JSTRING(schema), _JSTRING(attribute));
	return string ? _CSTRING(string) : NULL;
}

int attribute_set_get_int(JNIEnv *env, jobject attrs, char *attribute, char *schema, int default_value)
{
	if (!attrs)
		return default_value;

	if (!schema)
		schema = "http://schemas.android.com/apk/res/android";

	return J__AttributeSet__getAttributeIntValue(env, attrs, _JSTRING(schema), _JSTRING(attribute), default_value);
}

JavaVM *jvm;

// TODO: use this everywhere, not just for gdb helper functions
JNIEnv *get_jni_env(void)
{
	JNIEnv *env;
	(*jvm)->GetEnv(jvm, (void **)&env, JNI_VERSION_1_6);
	return env;
}

JNIEnv *_gdb_get_jni_env(void)
{
	return get_jni_env();
}

void _gdb_get_java_stack_trace(void)
{
	JNIEnv *env = get_jni_env();
	(*env)->ExceptionDescribe(env);
}

void _atl_callback_exception(JNIEnv *env, const char *where)
{
	if (!(*env)->ExceptionCheck(env))
		return;
	fprintf(stderr, "ATL: uncaught Java exception in %s:\n", where);
	(*env)->ExceptionDescribe(env);
	static int abort_on_exception = -1;
	if (abort_on_exception < 0) {
		const char *value = getenv("ATL_ABORT_ON_CALLBACK_EXCEPTION");
		abort_on_exception = value && *value && strcmp(value, "0");
	}
	if (abort_on_exception)
		abort();
	(*env)->ExceptionClear(env);
}

void _gdb_force_java_stack_trace(void)
{
	JNIEnv *env = get_jni_env();
	(*env)->ThrowNew(env, _CACHED_CLASS(Exception), "forced stack trace");
	(*env)->ExceptionDescribe(env);
	(*env)->ExceptionClear(env);
}

extern char *apk_path;
void extract_from_apk(const char *path, const char *target)
{
	JNIEnv *env = get_jni_env();
	J__AssetManager__extractFromAPK(env, _JSTRING(apk_path), _JSTRING(path), _JSTRING(target));
}

/* logging with fallback to stderr */

typedef int __android_log_vprint_type(int prio, const char *tag, const char *fmt, va_list ap);

static int fallback_verbose_log(int prio, const char *tag, const char *fmt, va_list ap)
{
	int ret;

	static pthread_mutex_t mutex = PTHREAD_MUTEX_INITIALIZER;
	pthread_mutex_lock(&mutex);
	static char buf[1024];
	ret = vsnprintf(buf, sizeof(buf), fmt, ap);
	fprintf(stderr, "%w64u: %s\n", (uint64_t)pthread_self(), buf);
	pthread_mutex_unlock(&mutex);

	return ret;
}

static int android_log_vprintf(int prio, const char *tag, const char *fmt, va_list ap)
{

	static __android_log_vprint_type *_android_log_vprintf = NULL;
	if (!_android_log_vprintf) {
		_android_log_vprintf = dlsym(RTLD_DEFAULT, "__android_log_vprint");

		if (!_android_log_vprintf) {
			_android_log_vprintf = &fallback_verbose_log;
		}
	}

	return _android_log_vprintf(prio, tag, fmt, ap);
}

int android_log_printf(android_LogPriority prio, const char *tag, const char *fmt, ...)
{
	int ret;

	va_list ap;
	va_start(ap, fmt);

	ret = android_log_vprintf(prio, tag, fmt, ap);

	va_end(ap);

	return ret;
}

void *get_nio_buffer(JNIEnv *env, jobject buffer, jarray *array_ref, jbyte **array)
{
	jclass class;
	void *pointer;
	int elementSizeShift, position;

	if (!buffer) {
		*array_ref = NULL;
		return NULL;
	}
	class = _CLASS(buffer);
	pointer = _PTR((*env)->GetLongField(env, buffer, _FIELD_ID(class, "address", "J")));
	elementSizeShift = (*env)->GetIntField(env, buffer, _FIELD_ID(class, "_elementSizeShift", "I"));
	position = (*env)->GetIntField(env, buffer, _FIELD_ID(class, "position", "I"));
	if (pointer) { // buffer is direct
		*array_ref = NULL;
		pointer += position << elementSizeShift;
	} else { // buffer is indirect
		*array_ref = J__Buffer__array(env, buffer);
		jint offset = J__Buffer__arrayOffset(env, buffer);
		pointer = *array = (*env)->GetPrimitiveArrayCritical(env, *array_ref, NULL);
		pointer += (offset + position) << elementSizeShift;
	}
	return pointer;
}

void release_nio_buffer(JNIEnv *env, jarray array_ref, jbyte *array)
{
	if (array_ref)
		(*env)->ReleasePrimitiveArrayCritical(env, array_ref, array, 0);
}

int get_nio_buffer_size(JNIEnv *env, jobject buffer)
{
	jclass class = _CLASS(buffer);

	int limit = (*env)->GetIntField(env, buffer, _FIELD_ID(class, "limit", "I"));
	int position = (*env)->GetIntField(env, buffer, _FIELD_ID(class, "position", "I"));

	return limit - position;
}

/* Calling these functions while snapshotting will cause Gtk to not snapshot the affected widgets.
 * Below are "safe" wrappers which will postpone the calls if inside a snapshot.
 * Specifically, gtk_widget_add_tick_callback will make sure the calls are made in the next
 * Update phase. */

/* callbacks */
static gboolean queue_set_text(GtkWidget *label, GdkFrameClock *frame_clock, gpointer str)
{
	gtk_label_set_text(GTK_LABEL(label), str);
	/* we always call strdup so we always want to free */
	free(str);
	return G_SOURCE_REMOVE;
}

static gboolean queue_queue_allocate(GtkWidget *widget, GdkFrameClock *frame_clock, gpointer user_data)
{
	gtk_widget_queue_allocate(widget);
	return G_SOURCE_REMOVE;
}

static gboolean queue_queue_resize(GtkWidget *widget, GdkFrameClock *frame_clock, gpointer user_data)
{
	gtk_widget_queue_resize(widget);
	return G_SOURCE_REMOVE;
}

/*
 * Asks GDK to render the widget's window, after a gtk_widget_queue_draw().
 *
 * gtk_widget_queue_draw() marks the widget and its ancestors up to the first one that is marked
 * already, where GTK takes a render as queued; only an unmarked window asks GDK for one. The
 * window can keep its mark without a render to come: seen in Bumble when GTK gave up a layout
 * ("gdk-frame-clock: layout continuously requested, giving up after 4 tries") as an activity
 * came to the front. From then on gtk_widget_queue_draw() on the window itself led to no paint
 * phase and the window showed its last frame for good, with the app running and taking input;
 * gdk_surface_queue_render() brought the frames back at once.
 * **Inference**, not read from a debugger: the paint after the given-up layout found the window
 * without a valid allocation and skipped its snapshot, which is what would have cleared the mark.
 */
void atl_queue_render(GtkWidget *widget)
{
	if (!widget || !gtk_widget_get_mapped(widget))
		return;
	GtkNative *native = gtk_widget_get_native(widget);
	GdkSurface *surface = native ? gtk_native_get_surface(native) : NULL;
	if (surface)
		gdk_surface_queue_render(surface);
}

/* Some functions call gtk_widget_queue_allocate or similar internally.
 * To prevent that from breaking the snapshotting process, when called at the wrong time,
 * we have to follow those functions with this pile of hacks that will unset the problematic flags. */
extern int snapshot_in_progress;
void atl_ensure_widget_snapshotability(GtkWidget *widget)
{
	if (snapshot_in_progress) {
		GtkAllocation allocation;
		GtkWidget *holder = gtk_widget_get_parent(widget);
		/* A widget its parent allocated with a transform (the window's box: density scale and
		 * landscape turn; a zoomed GTK-styled widget or WebView) must get that transform again:
		 * gtk_widget_size_allocate() below would replace it with a plain offset, and the content
		 * was drawn enlarged by the density scale until the next layout (a page whose view got an
		 * alpha while a frame was drawn, as in a ViewPager2 fake drag). */
		gboolean transformed = FALSE;
		if (holder && ATL_IS_ROTATE_BOX(holder)) {
			gtk_widget_get_request_mode(widget);
			atl_rotate_box_reallocate_child(ATL_ROTATE_BOX(holder));
			transformed = TRUE;
		} else if (holder && WRAPPER_IS_WIDGET(holder) && WRAPPER_WIDGET(holder)->child == widget) {
			gtk_widget_get_request_mode(widget);
			transformed = wrapper_widget_reallocate_zoomed_child(WRAPPER_WIDGET(holder));
		}
		if (!transformed && WRAPPER_IS_WIDGET(widget) && WRAPPER_WIDGET(widget)->view_transform) {
			/* a rotated or scaled view */
			gtk_widget_get_request_mode(widget);
			gtk_widget_allocate(widget, gtk_widget_get_width(widget), gtk_widget_get_height(widget), -1,
			                    gsk_transform_ref(WRAPPER_WIDGET(widget)->view_transform));
			transformed = TRUE;
		}
		if (transformed) {
			if (holder)
				atl_ensure_widget_snapshotability(holder);
			return;
		}
		G_GNUC_BEGIN_IGNORE_DEPRECATIONS
		/* we probably don't need to use this deprecated function but it sure is convenient */
		gtk_widget_get_allocation(widget, &allocation);
		G_GNUC_END_IGNORE_DEPRECATIONS
		/* this clears resize request, which seems to be necessary in some cases */
		gtk_widget_get_request_mode(widget);
		gtk_widget_size_allocate(widget, &allocation, gtk_widget_get_baseline(widget));
		// maybe we should schedule a call to queue_queue_allocate, but that causes problems in composeUI apps.

		/* the problematic flags get set all the way up the hierarchy */
		GtkWidget *parent = gtk_widget_get_parent(widget);
		if (parent) {
			atl_ensure_widget_snapshotability(parent);
		}
	}
}

void atl_safe_gtk_label_set_text(GtkLabel *label, const char *str)
{
	if (!snapshot_in_progress) {
		gtk_label_set_text(label, str);
	} else {
		/* strdup since the string may not exist by the time the callback runs */
		gtk_widget_add_tick_callback(GTK_WIDGET(label), queue_set_text, (gpointer)strdup(str), NULL);
	}
}

void atl_safe_gtk_widget_set_visible(GtkWidget *widget, gboolean visible)
{
	gtk_widget_set_visible(widget, visible);
	GtkWidget *parent = gtk_widget_get_parent(widget);
	if (parent) {
		atl_ensure_widget_snapshotability(parent);
	}
}

void atl_safe_gtk_widget_queue_allocate(GtkWidget *widget)
{
	if (!snapshot_in_progress) {
		gtk_widget_queue_allocate(widget);
	} else {
		gtk_widget_add_tick_callback(widget, queue_queue_allocate, NULL, NULL);
	}
}

void atl_safe_gtk_widget_queue_resize(GtkWidget *widget)
{
	if (!snapshot_in_progress) {
		gtk_widget_queue_resize(widget);
	} else {
		gtk_widget_add_tick_callback(widget, queue_queue_resize, NULL, NULL);
	}
}

GVariant *intent_serialize(JNIEnv *env, jobject intent)
{
	if (!intent)
		return NULL;
	jstring action_jstr = _GET_OBJ_FIELD(intent, "action", "Ljava/lang/String;");
	jobject component = _GET_OBJ_FIELD(intent, "component", "Landroid/content/ComponentName;");
	jstring className_jstr = component ? _GET_OBJ_FIELD(component, "mClass", "Ljava/lang/String;") : NULL;
	jstring data_jstr = J__Intent__getDataString(env, intent);

	GVariantBuilder extras_builder;
	g_variant_builder_init(&extras_builder, G_VARIANT_TYPE_VARDICT);
	jobject extras = _GET_OBJ_FIELD(intent, "extras", "Landroid/os/Bundle;");
	jobject extras_key_set = J__BaseBundle__keySet(env, extras);
	jobjectArray extras_keys = J__Set__toArray(env, extras_key_set);
	jsize extras_keys_length = (*env)->GetArrayLength(env, extras_keys);
	jclass parcelable_class = _CACHED_CLASS(Parcelable);
	for (jint i = 0; i < extras_keys_length; i++) {
		jstring key_jstr = (*env)->GetObjectArrayElement(env, extras_keys, i);
		jobject value_jobj = J__BaseBundle__get(env, extras, key_jstr);
		if (!key_jstr || !value_jobj)
			continue;
		const char *key = (*env)->GetStringUTFChars(env, key_jstr, NULL);
		if ((*env)->IsInstanceOf(env, value_jobj, _CLASS(key_jstr))) {
			const char *value = (*env)->GetStringUTFChars(env, value_jobj, NULL);
			g_variant_builder_add(&extras_builder, "{sv}", key, g_variant_new_string(value));
			(*env)->ReleaseStringUTFChars(env, value_jobj, value);
		} else if ((*env)->IsInstanceOf(env, value_jobj, parcelable_class)) {
			GVariantBuilder parcel_builder;
			g_variant_builder_init(&parcel_builder, G_VARIANT_TYPE_TUPLE);
			jobject parcel = J_new__GVariantBuilderParcel(env, _INTPTR(&parcel_builder));
			J__Parcel__writeParcelable(env, parcel, value_jobj, 0);
			GVariant *parcel_variant = g_variant_builder_end(&parcel_builder);
			g_variant_builder_add(&extras_builder, "{sv}", key, parcel_variant);
			(*env)->DeleteLocalRef(env, parcel);
		} else {
			printf("intent_serialize: skipping non-string, non-parcelable extra: %s\n", key);
		}
		(*env)->ReleaseStringUTFChars(env, key_jstr, key);
		(*env)->DeleteLocalRef(env, key_jstr);
		(*env)->DeleteLocalRef(env, value_jobj);
	}

	const char *action = action_jstr ? (*env)->GetStringUTFChars(env, action_jstr, NULL) : NULL;
	const char *className = className_jstr ? (*env)->GetStringUTFChars(env, className_jstr, NULL) : NULL;
	const char *data = data_jstr ? (*env)->GetStringUTFChars(env, data_jstr, NULL) : NULL;
	const char *dbus_name = g_application_get_application_id(g_application_get_default());
	GVariant *variant = g_variant_new(INTENT_G_VARIANT_TYPE_STRING, action ?: "", className ?: "", data ?: "", &extras_builder, dbus_name);
	if (action_jstr)
		(*env)->ReleaseStringUTFChars(env, action_jstr, action);
	if (className_jstr)
		(*env)->ReleaseStringUTFChars(env, className_jstr, className);
	if (data_jstr)
		(*env)->ReleaseStringUTFChars(env, data_jstr, data);
	return variant;
}

jobject intent_deserialize(JNIEnv *env, GVariant *variant)
{
	const char *action;
	const char *className;
	const char *data;
	GVariantIter *extras;
	g_variant_get(variant, INTENT_G_VARIANT_TYPE_STRING, &action, &className, &data, &extras, NULL);
	if (action && action[0] == '\0')
		action = NULL;
	if (className && className[0] == '\0')
		className = NULL;
	if (data && data[0] == '\0')
		data = NULL;

	jobject intent = J_new__Intent(env);
	_SET_OBJ_FIELD(intent, "action", "Ljava/lang/String;", _JSTRING(action));
	if (className)
		J__Intent__setClassName(env, intent, _GET_STATIC_OBJ_FIELD(_CACHED_CLASS(Context), "this_application", "Landroid/app/Application;"), _JSTRING(className));
	if (data)
		_SET_OBJ_FIELD(intent, "data", "Landroid/net/Uri;", J__Uri__parse(env, _JSTRING(data)));
	const char *key;
	GVariant *value;
	while (g_variant_iter_loop(extras, "{sv}", &key, &value)) {
		if (g_variant_is_of_type(value, G_VARIANT_TYPE_STRING)) {
			J__Intent__putExtraCharSequence(env, intent, _JSTRING(key), _JSTRING(g_variant_get_string(value, NULL)));
		} else if (g_variant_is_of_type(value, G_VARIANT_TYPE_INT32)) {
			J__Intent__putExtraInt(env, intent, _JSTRING(key), g_variant_get_int32(value));
		} else if (g_variant_is_of_type(value, G_VARIANT_TYPE_INT64)) {
			J__Intent__putExtraLong(env, intent, _JSTRING(key), g_variant_get_int64(value));
		} else if (g_variant_is_of_type(value, G_VARIANT_TYPE_BYTESTRING)) {
			gsize size;
			const int8_t *message = g_variant_get_fixed_array(value, &size, 1);
			jbyteArray bytesMessage = (*env)->NewByteArray(env, size);
			(*env)->SetByteArrayRegion(env, bytesMessage, 0, size, message);
			J__Intent__putExtraByteArray(env, intent, _JSTRING(key), bytesMessage);
		} else if (g_variant_is_of_type(value, G_VARIANT_TYPE_TUPLE)) {
			GVariantIter parcel_iter;
			g_variant_iter_init(&parcel_iter, value);
			jobject class_loader = J__Context__getClassLoader(env, _GET_STATIC_OBJ_FIELD(_CACHED_CLASS(Context), "this_application", "Landroid/app/Application;"));
			jobject parcel = J_new__GVariantIterParcel(env, _INTPTR(&parcel_iter));
			jobject parcelable = J__Parcel__readParcelable(env, parcel, class_loader);
			if ((*env)->ExceptionCheck(env)) {
				(*env)->ExceptionDescribe(env);
				(*env)->ExceptionClear(env);
			}
			J__Intent__putExtraParcelable(env, intent, _JSTRING(key), parcelable);
			(*env)->DeleteLocalRef(env, parcelable);
			(*env)->DeleteLocalRef(env, parcel);
		}
	}
	g_variant_iter_free(extras);
	return intent;
}

const char *intent_actionname_from_type(int type)
{
	switch (type) {
		case 0:
			return "app.startActivity";
		case 1:
			return "app.startService";
		case 2:
			return "app.sendBroadcast";
		default:
			return NULL;
	}
}

extern GtkWidget *window;
extern GThread *main_thread_id;

/* bumped when a font file is added, so that the font maps of other threads drop their caches */
static gint font_generation;

void atl_pango_fonts_changed(void)
{
	g_atomic_int_inc(&font_generation);
}

struct thread_pango {
	PangoFontMap *font_map;
	PangoContext *context;
	gint font_generation;
};

static void free_thread_pango_context(gpointer data)
{
	struct thread_pango *thread_pango = data;
	g_object_unref(thread_pango->context);
	g_object_unref(thread_pango->font_map);
	g_free(thread_pango);
}

/* Pango objects are not thread-safe, and the window's context belongs to the main thread; apps lay
 * out text on other threads too (Instagram's BackgroundLayoutPreparer crashed inside Pango). Font
 * maps are not thread-safe either: when the main thread's font map dropped its caches for a font
 * an app had added, React Native measuring text on its JS thread crashed in Pango (Discord). So
 * other threads get a font map and context of their own, with the window's resolution and font
 * options so that text measures the same; added fonts reach them through font_generation. */
PangoContext *atl_pango_context(void)
{
	static GPrivate thread_context = G_PRIVATE_INIT(free_thread_pango_context);
	static double resolution;
	static cairo_font_options_t *font_options;
	static gboolean have_main_settings;

	if (g_thread_self() == main_thread_id) {
		PangoContext *main_context = gtk_widget_get_pango_context(window);
		if (!have_main_settings) {
			resolution = pango_cairo_context_get_resolution(main_context);
			const cairo_font_options_t *options = pango_cairo_context_get_font_options(main_context);
			if (options)
				font_options = cairo_font_options_copy(options);
			have_main_settings = TRUE;
		}
		return main_context;
	}
	struct thread_pango *thread_pango = g_private_get(&thread_context);
	gint generation = g_atomic_int_get(&font_generation);
	if (!thread_pango) {
		thread_pango = g_new0(struct thread_pango, 1);
		thread_pango->font_map = pango_cairo_font_map_new();
		thread_pango->context = pango_font_map_create_context(thread_pango->font_map);
		thread_pango->font_generation = generation;
		if (resolution > 0)
			pango_cairo_context_set_resolution(thread_pango->context, resolution);
		if (font_options)
			pango_cairo_context_set_font_options(thread_pango->context, font_options);
		g_private_set(&thread_context, thread_pango);
	} else if (thread_pango->font_generation != generation) {
		thread_pango->font_generation = generation;
		if (PANGO_IS_FC_FONT_MAP(thread_pango->font_map))
			pango_fc_font_map_config_changed(PANGO_FC_FONT_MAP(thread_pango->font_map));
		pango_context_changed(thread_pango->context);
	}
	return thread_pango->context;
}

/* DEBUG ONLY (not for merge): when $ATL_VIEWDUMP.gtk appears, log the state of the window's
 * widgets and frame clock, then try, one second apart, what makes GTK paint again */
static GtkWindow *debug_window;
static int debug_step;
static void debug_phase(GdkFrameClock *clock, const char *name)
{
	fprintf(stderr, "GTKDBG clock %s frame=%" G_GINT64_FORMAT "\n", name, gdk_frame_clock_get_frame_counter(clock));
}
static void debug_tree(GtkWidget *widget, int depth, int max_depth)
{
	fprintf(stderr, "GTKDBG %*s%s %p visible=%d child_visible=%d mapped=%d realized=%d %dx%d opacity=%.2f\n", depth * 2, "", G_OBJECT_TYPE_NAME(widget), widget,
	        gtk_widget_get_visible(widget), gtk_widget_get_child_visible(widget), gtk_widget_get_mapped(widget), gtk_widget_get_realized(widget),
	        gtk_widget_get_width(widget), gtk_widget_get_height(widget), gtk_widget_get_opacity(widget));
	if (depth < max_depth)
		for (GtkWidget *child = gtk_widget_get_first_child(widget); child; child = gtk_widget_get_next_sibling(child))
			debug_tree(child, depth + 1, max_depth);
}
static void debug_queue_all(GtkWidget *widget)
{
	gtk_widget_queue_draw(widget);
	for (GtkWidget *child = gtk_widget_get_first_child(widget); child; child = gtk_widget_get_next_sibling(child))
		debug_queue_all(child);
}
static gboolean debug_steps(gpointer data)
{
	GdkSurface *surface = gtk_native_get_surface(GTK_NATIVE(debug_window));
	GtkWidget *stack = g_object_get_data(G_OBJECT(debug_window), "activity-stack");
	switch (debug_step++) {
		case 0:
			fprintf(stderr, "GTKDBG step 1: gtk_widget_queue_draw(window)\n");
			gtk_widget_queue_draw(GTK_WIDGET(debug_window));
			break;
		case 1:
			fprintf(stderr, "GTKDBG step 2: gdk_surface_queue_render\n");
			gdk_surface_queue_render(surface);
			break;
		case 2:
			fprintf(stderr, "GTKDBG step 3: nothing\n");
			(void)stack;
			break;
		case 3:
			fprintf(stderr, "GTKDBG step 4: queue_draw on every widget\n");
			debug_queue_all(GTK_WIDGET(debug_window));
			break;
		case 4:
			fprintf(stderr, "GTKDBG step 5: queue_resize on the window\n");
			gtk_widget_queue_resize(GTK_WIDGET(debug_window));
			break;
		default:
			fprintf(stderr, "GTKDBG done\n");
			debug_step = 0;
			return G_SOURCE_REMOVE;
	}
	return G_SOURCE_CONTINUE;
}
static gboolean debug_poll(gpointer data)
{
	static gboolean connected;
	char *node_req = g_strdup_printf("%s.node", getenv("ATL_VIEWDUMP"));
	if (debug_window && g_file_test(node_req, G_FILE_TEST_EXISTS)) {
		unlink(node_req);
		char *node_out = g_strdup_printf("%s.node.out", getenv("ATL_VIEWDUMP"));
		GdkPaintable *paintable = gtk_widget_paintable_new(GTK_WIDGET(debug_window));
		GtkSnapshot *snapshot = gtk_snapshot_new();
		gdk_paintable_snapshot(paintable, snapshot, gtk_widget_get_width(GTK_WIDGET(debug_window)), gtk_widget_get_height(GTK_WIDGET(debug_window)));
		GskRenderNode *node = gtk_snapshot_free_to_node(snapshot);
		GError *error = NULL;
		if (!node || !gsk_render_node_write_to_file(node, node_out, &error))
			fprintf(stderr, "GTKDBG node dump failed: %s\n", error ? error->message : "no node");
		else
			fprintf(stderr, "GTKDBG node dump written\n");
		g_clear_pointer(&node, gsk_render_node_unref);
		g_object_unref(paintable);
		g_free(node_out);
	}
	g_free(node_req);
	char *req = g_strdup_printf("%s.gtk", getenv("ATL_VIEWDUMP"));
	if (debug_window && g_file_test(req, G_FILE_TEST_EXISTS)) {
		unlink(req);
		GdkSurface *surface = gtk_native_get_surface(GTK_NATIVE(debug_window));
		GdkFrameClock *clock = gdk_surface_get_frame_clock(surface);
		fprintf(stderr, "GTKDBG window visible=%d mapped=%d surface mapped=%d state=0x%x frame=%" G_GINT64_FORMAT " snapshot_in_progress=%d\n", gtk_widget_get_visible(GTK_WIDGET(debug_window)),
		        gtk_widget_get_mapped(GTK_WIDGET(debug_window)), gdk_surface_get_mapped(surface), gdk_toplevel_get_state(GDK_TOPLEVEL(surface)), gdk_frame_clock_get_frame_counter(clock), snapshot_in_progress);
		debug_tree(GTK_WIDGET(debug_window), 0, 7);
		if (!connected) {
			connected = TRUE;
			g_signal_connect(clock, "layout", G_CALLBACK(debug_phase), "layout");
			g_signal_connect(clock, "paint", G_CALLBACK(debug_phase), "paint");
			g_signal_connect(clock, "after-paint", G_CALLBACK(debug_phase), "after-paint");
		}
		debug_step = 0;
		g_timeout_add(1500, debug_steps, NULL);
	}
	g_free(req);
	return G_SOURCE_CONTINUE;
}
void atl_debug_start(GtkWidget *w)
{
	debug_window = GTK_WINDOW(w);
	if (getenv("ATL_VIEWDUMP"))
		g_timeout_add(500, debug_poll, NULL);
}
