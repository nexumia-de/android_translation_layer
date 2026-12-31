#include <math.h>
#include <gtk/gtk.h>

#include "../defines.h"
#include "../util.h"

#include "../generated_headers/android_view_View.h"

#include "WrapperWidget.h"
#include "../graphics/node_patch.h"
#include "atl_rotate_box.h"
#include "src/api-impl-jni/views/AndroidLayout.h"

G_DEFINE_TYPE(WrapperWidget, wrapper_widget, GTK_TYPE_WIDGET)

typedef enum { ATL_ID = 1,
	       ATL_ID_NAME,
	       ATL_CLASS_NAME,
	       ATL_SUPER_CLASS_NAMES,
	       N_PROPERTIES } WrapperWidgetProperty;
static GParamSpec *wrapper_widget_properties[N_PROPERTIES] = {
	NULL,
};

static void wrapper_widget_set_property(GObject *object, guint property_id, const GValue *value, GParamSpec *pspec)
{
	switch ((WrapperWidgetProperty)property_id) {
		default:
			G_OBJECT_WARN_INVALID_PROPERTY_ID(object, property_id, pspec);
			break;
	}
}

static void wrapper_widget_get_property(GObject *object, guint property_id, GValue *value, GParamSpec *pspec)
{
	WrapperWidget *self = WRAPPER_WIDGET(object);

	JNIEnv *env = get_jni_env();

	jobject jobj = self->jobj;
	jclass class = _CLASS(jobj);

	switch ((WrapperWidgetProperty)property_id) {
		case ATL_ID: {
			jint id_jint = J__View__getId(env, jobj);
			if ((*env)->ExceptionCheck(env))
				atl_callback_exception(env);

			const char *id = g_markup_printf_escaped("0x%08x", id_jint);
			g_value_set_string(value, id);
			break;
		}

		case ATL_ID_NAME: {
			jstring id_name_jstring = J__View__getIdName(env, jobj);
			if ((*env)->ExceptionCheck(env))
				atl_callback_exception(env);

			const char *id_name = (*env)->GetStringUTFChars(env, id_name_jstring, NULL);
			g_value_set_string(value, id_name);

			(*env)->ReleaseStringUTFChars(env, id_name_jstring, id_name);
			break;
		}

		case ATL_CLASS_NAME: {
			jstring class_name_jstring = J__Class__getName(env, class);
			if ((*env)->ExceptionCheck(env))
				atl_callback_exception(env);

			const char *class_name = (*env)->GetStringUTFChars(env, class_name_jstring, NULL);
			g_value_set_string(value, class_name);

			(*env)->ReleaseStringUTFChars(env, class_name_jstring, class_name);
			break;
		}

		case ATL_SUPER_CLASS_NAMES: {
			jstring super_classes_names_obj = J__View__getAllSuperClasses(env, jobj);
			if ((*env)->ExceptionCheck(env))
				atl_callback_exception(env);

			const char *super_classes_names = (*env)->GetStringUTFChars(env, super_classes_names_obj, NULL);
			g_value_set_string(value, super_classes_names);

			(*env)->ReleaseStringUTFChars(env, super_classes_names_obj, super_classes_names);
			break;
		}

		default:
			G_OBJECT_WARN_INVALID_PROPERTY_ID(object, property_id, pspec);
			break;
	}
}

static void wrapper_widget_init(WrapperWidget *wrapper_widget)
{
	wrapper_widget->clip_children = true;
}

static void wrapper_widget_clear_recording(WrapperWidget *wrapper);

static void wrapper_widget_dispose(GObject *wrapper_widget)
{
	g_clear_pointer(&WRAPPER_WIDGET(wrapper_widget)->view_transform, gsk_transform_unref);
	GtkWidget *widget = GTK_WIDGET(wrapper_widget);
	GtkWidget *child = gtk_widget_get_first_child(widget);
	while (child) {
		GtkWidget *_child = gtk_widget_get_next_sibling(child);
		gtk_widget_unparent(child);
		child = _child;
	}
	WrapperWidget *wrapper = WRAPPER_WIDGET(wrapper_widget);
	wrapper_widget_clear_recording(wrapper);
	g_clear_pointer(&wrapper->draw_children, g_array_unref);
	if (wrapper->jvm) {
		JNIEnv *env;
		(*wrapper->jvm)->GetEnv(wrapper->jvm, (void **)&env, JNI_VERSION_1_6);
		if (wrapper->jobj)
			_WEAK_UNREF(wrapper->jobj);
		if (wrapper->canvas)
			_UNREF(wrapper->canvas);
	}
	G_OBJECT_CLASS(wrapper_widget_parent_class)->dispose(wrapper_widget);
}

GtkSizeRequestMode wrapper_widget_get_request_mode(GtkWidget *widget)
{
	WrapperWidget *wrapper = WRAPPER_WIDGET(widget);
	return gtk_widget_get_request_mode(wrapper->child);
}

void wrapper_widget_measure(GtkWidget *widget, GtkOrientation orientation, int for_size, int *minimum, int *natural, int *minimum_baseline, int *natural_baseline)
{
	WrapperWidget *wrapper = WRAPPER_WIDGET(widget);
	if (wrapper->child_zoom > 0) {
		double zoom = wrapper->child_zoom;
		gtk_widget_measure(wrapper->child, orientation, for_size >= 0 ? (int)(for_size / zoom) : -1, minimum, natural, NULL, NULL);
		*minimum = ceil(*minimum * zoom);
		*natural = ceil(*natural * zoom);
		if (minimum_baseline)
			*minimum_baseline = -1;
		if (natural_baseline)
			*natural_baseline = -1;
	} else {
		gtk_widget_measure(wrapper->child, orientation, for_size, minimum, natural, minimum_baseline, natural_baseline);
	}
	if (orientation == GTK_ORIENTATION_HORIZONTAL && (wrapper->layout_width > 0)) {
		*minimum = *natural = wrapper->layout_width;
	} else if (orientation == GTK_ORIENTATION_VERTICAL && (wrapper->layout_height > 0)) {
		*minimum = *natural = wrapper->layout_height;
	}
}

void wrapper_widget_allocate(GtkWidget *widget, int width, int height, int baseline)
{
	WrapperWidget *wrapper = WRAPPER_WIDGET(widget);
	if (!width && !height) {
		width = wrapper->real_width;
		height = wrapper->real_height;
	}
	GtkAllocation allocation = {
		.x = 0,
		.y = 0,
		.width = width,
		.height = height,
	};

	if (wrapper->have_custom_computeScroll) {
		// The child needs to know its size before calling computeScroll, so we allocate it twice.
		// second allocate will not trigger onLayout, because of unchanged size
		gtk_widget_size_allocate(wrapper->child, &allocation, baseline);

		JNIEnv *env;
		(*wrapper->jvm)->GetEnv(wrapper->jvm, (void **)&env, JNI_VERSION_1_6);
		J__View__computeScroll(env, wrapper->jobj);
		if ((*env)->ExceptionCheck(env))
			atl_callback_exception(env);
		allocation.x = -J__View__getScrollX(env, wrapper->jobj);
		allocation.y = -J__View__getScrollY(env, wrapper->jobj);
	}

	if (ATL_IS_ANDROID_LAYOUT(gtk_widget_get_layout_manager(wrapper->child))) {
		AndroidLayout *layout = ATL_ANDROID_LAYOUT(gtk_widget_get_layout_manager(wrapper->child));
		if (layout->real_width != width || layout->real_height != height) {
			layout->real_width = width;
			layout->real_height = height;
			if (!layout->needs_allocation)
				atl_safe_gtk_widget_queue_allocate(wrapper->child);
		}
		if (layout->needs_allocation)
			gtk_widget_size_allocate(wrapper->child, &allocation, baseline);
		else
			gtk_widget_size_allocate(wrapper->child, &(GtkAllocation){.x = allocation.x, .y = allocation.y}, baseline);
	} else if (wrapper->child_zoom > 0) {
		double zoom = wrapper->child_zoom;
		GskTransform *transform = gsk_transform_translate(NULL, &GRAPHENE_POINT_INIT(allocation.x, allocation.y));
		transform = gsk_transform_scale(transform, zoom, zoom);
		gtk_widget_allocate(wrapper->child, floor(width / zoom), floor(height / zoom), -1, transform);
	} else {
		gtk_widget_size_allocate(wrapper->child, &allocation, baseline);
	}
	if (wrapper->background)
		gtk_widget_size_allocate(wrapper->background, &allocation, baseline);
}

/* allocates a zoomed child again as it is, with its zoom (see atl_ensure_widget_snapshotability);
 * FALSE if the child is not zoomed */
gboolean wrapper_widget_reallocate_zoomed_child(WrapperWidget *wrapper)
{
	double zoom = wrapper->child_zoom;

	if (!(zoom > 0) || !wrapper->child || ATL_IS_ANDROID_LAYOUT(gtk_widget_get_layout_manager(wrapper->child)))
		return FALSE;
	gtk_widget_allocate(wrapper->child, floor(gtk_widget_get_width(GTK_WIDGET(wrapper)) / zoom),
	                    floor(gtk_widget_get_height(GTK_WIDGET(wrapper)) / zoom), -1, gsk_transform_scale(NULL, zoom, zoom));
	return TRUE;
}

/* As on Android, a view is clipped to its bounds when its parent clips its
 * children (ViewGroup.clipChildren, true unless the app says otherwise) */
bool wrapper_widget_clipped_by_parent(WrapperWidget *wrapper)
{
	GtkWidget *parent = gtk_widget_get_parent(GTK_WIDGET(wrapper));
	GtkWidget *parent_wrapper = parent ? gtk_widget_get_parent(parent) : NULL;
	return !WRAPPER_IS_WIDGET(parent_wrapper) || WRAPPER_WIDGET(parent_wrapper)->clip_children;
}

/* a wrapper that GTK allocates itself (touch handling) clips with its overflow */
void wrapper_widget_update_overflow(WrapperWidget *wrapper)
{
	if (wrapper->needs_allocation)
		gtk_widget_set_overflow(GTK_WIDGET(wrapper), wrapper_widget_clipped_by_parent(wrapper) ? GTK_OVERFLOW_HIDDEN : GTK_OVERFLOW_VISIBLE);
}

/*
 * Display lists, as on Android: draw() of a view records its drawing once, and the
 * recording is shown again until the view itself is invalidated.
 *
 * GTK keeps the render node of every widget that was not queued for drawing, but
 * gtk_widget_queue_draw() drops the nodes of all ancestors too, so one animating
 * view made every ancestor run its Java draw() again in every frame. Now the wrapper
 * keeps what draw() appended (draw_node). The widgets that draw() snapshotted
 * (background, content, children: draw_children) are in it as their own nodes; when
 * GTK asks for a snapshot and the view was not invalidated, those widgets are
 * snapshotted again (GTK returns the kept node of each one that did not change) and
 * their old nodes in the recording are replaced by the new ones.
 *
 * draw() runs again when: the view was invalidated (wrapper_widget_queue_draw(),
 * wrapper_widget_invalidate_recording()), its size or the scale changed, a child
 * that drew nothing now draws something or the other way round, a child was
 * unparented, or a child's node is not found in the recording (GTK dropped it as
 * invisible, or it is below a node type atl_node_patch_apply() does not rebuild) and
 * its bounds changed.
 *
 * ATL_DRAW_STATS=1 prints every 5 seconds how many draw() calls ran and how many were
 * replaced by the recording, per class.
 */
struct draw_child {
	GtkWidget *parent; // not referenced (it may be the wrapper itself) and only compared
	GtkWidget *child;  // referenced
	GskRenderNode *node; // what the child drew (in the parent's coordinates), NULL for nothing
	gboolean in_recording; // the node is part of draw_node
};

struct recording {
	WrapperWidget *wrapper;
	GtkSnapshot *snapshot;
	struct recording *outer;
};
static struct recording *current_recording;

static int draw_stats = -1;
struct draw_stat {
	guint draws;
	guint replays;
	gint64 draw_us;
};
static GHashTable *draw_stats_table; // class name -> struct draw_stat
static gint64 draw_stats_since;
static guint draw_stats_replay_fallbacks;

static struct draw_stat *draw_stat_get(WrapperWidget *wrapper)
{
	static jmethodID get_name;
	JNIEnv *env = get_jni_env();
	jclass class = _CLASS(wrapper->jobj);
	if (!get_name) {
		jclass class_class = _CLASS(class);
		get_name = _METHOD(class_class, "getName", "()Ljava/lang/String;");
		(*env)->DeleteLocalRef(env, class_class);
	}
	jstring name_jstr = (*env)->CallObjectMethod(env, class, get_name);
	const char *name = (*env)->GetStringUTFChars(env, name_jstr, NULL);
	if (!draw_stats_table)
		draw_stats_table = g_hash_table_new_full(g_str_hash, g_str_equal, g_free, g_free);
	struct draw_stat *stat = g_hash_table_lookup(draw_stats_table, name);
	if (!stat) {
		stat = g_new0(struct draw_stat, 1);
		g_hash_table_insert(draw_stats_table, g_strdup(name), stat);
	}
	(*env)->ReleaseStringUTFChars(env, name_jstr, name);
	(*env)->DeleteLocalRef(env, name_jstr);
	(*env)->DeleteLocalRef(env, class);
	return stat;
}

static gint draw_stat_compare(gconstpointer a, gconstpointer b, gpointer table)
{
	const struct draw_stat *stat_a = g_hash_table_lookup(table, a);
	const struct draw_stat *stat_b = g_hash_table_lookup(table, b);
	return (stat_b->draw_us > stat_a->draw_us) - (stat_b->draw_us < stat_a->draw_us);
}

static void draw_stats_print(void)
{
	gint64 now = g_get_monotonic_time();
	if (!draw_stats_since)
		draw_stats_since = now;
	if (now - draw_stats_since < 5 * G_USEC_PER_SEC || !draw_stats_table)
		return;
	GList *names = g_list_sort_with_data(g_hash_table_get_keys(draw_stats_table), draw_stat_compare, draw_stats_table);
	guint draws = 0, replays = 0;
	gint64 draw_us = 0;
	GString *line = g_string_new(NULL);
	int n = 0;
	for (GList *l = names; l; l = l->next) {
		struct draw_stat *stat = g_hash_table_lookup(draw_stats_table, l->data);
		draws += stat->draws;
		replays += stat->replays;
		if (n++ < 12)
			g_string_append_printf(line, "\n  %s: draw %u (%.1f ms) replay %u", (char *)l->data, stat->draws, stat->draw_us / 1000., stat->replays);
	}
	/* the time of a draw() includes the draw() calls of the views below it: the first entries are the roots */
	for (GList *l = names; l; l = l->next)
		draw_us = MAX(draw_us, ((struct draw_stat *)g_hash_table_lookup(draw_stats_table, l->data))->draw_us);
	fprintf(stderr, "ATL_DRAW_STATS %.1f s: draw() %u, replayed %u, replay failed %u, longest class %.1f ms%s\n",
	        (now - draw_stats_since) / 1e6, draws, replays, draw_stats_replay_fallbacks, draw_us / 1000., line->str);
	g_string_free(line, TRUE);
	g_list_free(names);
	g_hash_table_remove_all(draw_stats_table);
	draw_stats_replay_fallbacks = 0;
	draw_stats_since = now;
}

static void draw_child_clear(gpointer data)
{
	struct draw_child *draw_child = data;
	g_object_unref(draw_child->child);
	g_clear_pointer(&draw_child->node, gsk_render_node_unref);
}

static void wrapper_widget_clear_recording(WrapperWidget *wrapper)
{
	g_clear_pointer(&wrapper->draw_node, gsk_render_node_unref);
	if (wrapper->draw_children)
		g_array_set_size(wrapper->draw_children, 0);
	wrapper->draw_recorded = FALSE;
}

/* what the child draws now, in the parent's coordinates; a container is wrapped, since
 * gtk_snapshot_append_node() unpacks containers (GTK 4.22) and the node has to be found again */
static GskRenderNode *snapshot_child_to_node(GtkWidget *parent, GtkWidget *child)
{
	GtkSnapshot *snapshot = gtk_snapshot_new();
	gtk_widget_snapshot_child(parent, child, snapshot);
	GskRenderNode *node = gtk_snapshot_free_to_node(snapshot);
	if (node && gsk_render_node_get_node_type(node) == GSK_CONTAINER_NODE) {
		GskRenderNode *container = node;
		node = gsk_debug_node_new(container, g_strdup("atl-child"));
		gsk_render_node_unref(container);
	}
	return node;
}

void wrapper_widget_snapshot_child(GtkWidget *parent, GtkWidget *child, GtkSnapshot *snapshot)
{
	if (!current_recording || current_recording->snapshot != snapshot) {
		gtk_widget_snapshot_child(parent, child, snapshot);
		return;
	}
	WrapperWidget *wrapper = current_recording->wrapper;
	struct draw_child draw_child = {
		.parent = parent,
		.child = g_object_ref(child),
		.node = snapshot_child_to_node(parent, child),
	};
	if (draw_child.node)
		gtk_snapshot_append_node(snapshot, draw_child.node);
	if (!wrapper->draw_children) {
		wrapper->draw_children = g_array_new(FALSE, TRUE, sizeof(struct draw_child));
		g_array_set_clear_func(wrapper->draw_children, draw_child_clear);
	}
	g_array_append_val(wrapper->draw_children, draw_child);
}

/* replaces the children's nodes in the recording; with new_nodes == NULL it only finds out which are in it */
static gboolean wrapper_widget_patch_recording(WrapperWidget *wrapper, GskRenderNode **new_nodes)
{
	guint n_children = wrapper->draw_children ? wrapper->draw_children->len : 0;
	if (!n_children || !wrapper->draw_node)
		return TRUE;
	struct draw_child *draw_children = (struct draw_child *)wrapper->draw_children->data;
	struct atl_node_patch patch = {
		.old_nodes = g_new(GskRenderNode *, n_children),
		.new_nodes = g_new(GskRenderNode *, n_children),
		.found = g_new0(guint8, n_children),
	};
	guint *position = g_new(guint, n_children);
	for (guint i = 0; i < n_children; i++) {
		if (!draw_children[i].node || (new_nodes && !draw_children[i].in_recording))
			continue;
		position[patch.n_nodes] = i;
		patch.old_nodes[patch.n_nodes] = draw_children[i].node;
		patch.new_nodes[patch.n_nodes] = new_nodes ? new_nodes[i] : draw_children[i].node;
		patch.n_nodes++;
	}
	gboolean ok = TRUE;
	if (patch.n_nodes) {
		atl_node_patch_init(&patch);
		GskRenderNode *node = atl_node_patch_apply(wrapper->draw_node, &patch);
		atl_node_patch_clear(&patch);
		for (guint i = 0; i < patch.n_nodes; i++) {
			/* a widget drawn twice with the same node is found at its first entry only */
			for (guint j = 0; j < i && !patch.found[i]; j++)
				patch.found[i] = patch.found[j] && patch.old_nodes[j] == patch.old_nodes[i] && patch.new_nodes[j] == patch.new_nodes[i];
			if (!new_nodes)
				draw_children[position[i]].in_recording = patch.found[i];
			else if (!patch.found[i])
				ok = FALSE;
		}
		if (ok) {
			gsk_render_node_unref(wrapper->draw_node);
			wrapper->draw_node = node;
		} else {
			gsk_render_node_unref(node);
		}
	}
	g_free(patch.old_nodes);
	g_free(patch.new_nodes);
	g_free(patch.found);
	g_free(position);
	return ok;
}

static gboolean wrapper_widget_replay(WrapperWidget *wrapper, GtkSnapshot *snapshot)
{
	if (!wrapper->draw_recorded || wrapper->draw_dirty || wrapper->draw_width != wrapper->real_width || wrapper->draw_height != wrapper->real_height || wrapper->draw_scale != gtk_widget_get_scale_factor(GTK_WIDGET(wrapper)))
		return FALSE;
	guint n_children = wrapper->draw_children ? wrapper->draw_children->len : 0;
	struct draw_child *draw_children = n_children ? (struct draw_child *)wrapper->draw_children->data : NULL;
	GskRenderNode **new_nodes = g_new0(GskRenderNode *, n_children + 1);
	gboolean ok = TRUE;
	for (guint i = 0; i < n_children && ok; i++) {
		struct draw_child *draw_child = &draw_children[i];
		if (gtk_widget_get_parent(draw_child->child) != draw_child->parent) {
			ok = FALSE;
			break;
		}
		new_nodes[i] = snapshot_child_to_node(draw_child->parent, draw_child->child);
		if (!new_nodes[i] != !draw_child->node) {
			ok = FALSE;
		} else if (new_nodes[i] && !draw_child->in_recording) {
			/* not shown by the recording: stays so while it is at the same place */
			graphene_rect_t old_bounds, new_bounds;
			gsk_render_node_get_bounds(draw_child->node, &old_bounds);
			gsk_render_node_get_bounds(new_nodes[i], &new_bounds);
			ok = graphene_rect_equal(&old_bounds, &new_bounds);
		}
	}
	ok = ok && wrapper_widget_patch_recording(wrapper, new_nodes);
	for (guint i = 0; i < n_children; i++) {
		if (ok && new_nodes[i]) {
			gsk_render_node_unref(draw_children[i].node);
			draw_children[i].node = new_nodes[i];
		} else if (new_nodes[i]) {
			gsk_render_node_unref(new_nodes[i]);
		}
	}
	g_free(new_nodes);
	if (!ok) {
		draw_stats_replay_fallbacks++;
		return FALSE;
	}
	if (wrapper->draw_node)
		gtk_snapshot_append_node(snapshot, wrapper->draw_node);
	return TRUE;
}

/*
 * The snapshot the view's canvas draws into. GTK calls the snapshot functions from its main
 * loop, which runs inside a native method that never returns, so a local reference made here
 * is never freed: _SET_LONG_FIELD's GetObjectClass() added two per drawn view and frame, and
 * ART's local reference table grew until adding to it (it scans for free slots) took half of
 * the main thread (Duolingo, a few minutes after start).
 */
static void canvas_set_snapshot(JNIEnv *env, jobject canvas, GtkSnapshot *snapshot)
{
	static jfieldID snapshot_field = NULL;
	if (!snapshot_field) {
		jclass class = _CLASS(canvas);
		snapshot_field = _FIELD_ID(class, "snapshot", "J");
		(*env)->DeleteLocalRef(env, class);
	}
	(*env)->SetLongField(env, canvas, snapshot_field, _INTPTR(snapshot));
}

static void wrapper_widget_record(WrapperWidget *wrapper, GtkSnapshot *snapshot)
{
	JNIEnv *env = get_jni_env();
	wrapper_widget_clear_recording(wrapper);
	struct recording recording = {
		.wrapper = wrapper,
		.snapshot = gtk_snapshot_new(),
		.outer = current_recording,
	};
	current_recording = &recording;
	/* an invalidate() from inside draw() counts for the next frame */
	wrapper->draw_dirty = FALSE;
	canvas_set_snapshot(env, wrapper->canvas, recording.snapshot);
	J__View__draw(env, wrapper->jobj, wrapper->canvas);
	gboolean failed = (*env)->ExceptionCheck(env);
	if (failed)
		atl_callback_exception(env);
	canvas_set_snapshot(env, wrapper->canvas, NULL);
	current_recording = recording.outer;
	wrapper->draw_node = gtk_snapshot_free_to_node(recording.snapshot);
	wrapper->draw_width = wrapper->real_width;
	wrapper->draw_height = wrapper->real_height;
	wrapper->draw_scale = gtk_widget_get_scale_factor(GTK_WIDGET(wrapper));
	wrapper->draw_recorded = !failed;
	wrapper_widget_patch_recording(wrapper, NULL);
	if (wrapper->draw_node)
		gtk_snapshot_append_node(snapshot, wrapper->draw_node);
}

void wrapper_widget_invalidate_recording(WrapperWidget *wrapper)
{
	wrapper->draw_dirty = TRUE;
}

/* this is used to avoid queing layout changes in the middle of snapshotting */
int snapshot_in_progress = 0;
static void wrapper_widget_snapshot(GtkWidget *widget, GdkSnapshot *snapshot)
{
	snapshot_in_progress++;
	/* the local references the drawing makes are freed when it is done, see canvas_set_snapshot */
	JNIEnv *frame_env = get_jni_env();
	(*frame_env)->PushLocalFrame(frame_env, 16);

	WrapperWidget *wrapper = WRAPPER_WIDGET(widget);
	/* a view laid out with no width or no height shows nothing (a GtkLabel would still draw its
	 * ellipsis); both 0 means the size is not known yet */
	bool clip = (wrapper->real_height > 0 || wrapper->real_width > 0) && wrapper_widget_clipped_by_parent(wrapper);
	if (wrapper->alpha_zero) {
		/* A visible view with alpha 0 is still drawn (see native_setVisibility), at the smallest
		 * opacity GTK has. GTK draws a group with an opacity into an image first, in every frame
		 * the group changes: five such images per frame in Bumble's card stack, for nothing to
		 * see. An empty clip keeps the draw() and drops what it drew. */
		gtk_snapshot_push_clip(snapshot, &GRAPHENE_RECT_INIT(0, 0, 0, 0));
		clip = true;
	} else if (clip) {
		gtk_snapshot_push_clip(snapshot, &GRAPHENE_RECT_INIT(0, 0, wrapper->real_width, wrapper->real_height));
	}
	/* View.setRenderEffect(): the view's drawing is collected into a node, which the effect replaces */
	GtkSnapshot *effect_outer = NULL;
	if (wrapper->render_effect && !wrapper->alpha_zero && wrapper->real_width > 0 && wrapper->real_height > 0) {
		effect_outer = snapshot;
		snapshot = gtk_snapshot_new();
	}
	if (wrapper->have_custom_draw_method) {
		static int display_lists = -1;
		if (display_lists < 0)
			display_lists = !g_strcmp0(getenv("ATL_VIEW_DISPLAY_LISTS"), "0") ? 0 : 1;
		if (draw_stats < 0)
			draw_stats = getenv("ATL_DRAW_STATS") != NULL;
		struct draw_stat *stat = draw_stats ? draw_stat_get(wrapper) : NULL;
		/* a view that draws itself from inside its draw() (into a bitmap): that one is not recorded */
		gboolean record = display_lists;
		for (struct recording *recording = current_recording; recording; recording = recording->outer)
			if (recording->wrapper == wrapper)
				record = FALSE;
		if (record && wrapper_widget_replay(wrapper, snapshot)) {
			if (stat)
				stat->replays++;
		} else {
			gint64 start = stat ? g_get_monotonic_time() : 0;
			if (record) {
				wrapper_widget_record(wrapper, snapshot);
			} else {
				JNIEnv *env = get_jni_env();
				canvas_set_snapshot(env, wrapper->canvas, snapshot);
				J__View__draw(env, wrapper->jobj, wrapper->canvas);
				if ((*env)->ExceptionCheck(env))
					atl_callback_exception(env);
			}
			if (stat) {
				/* the table may have been emptied by a print during a nested draw() */
				stat = draw_stat_get(wrapper);
				stat->draws++;
				stat->draw_us += g_get_monotonic_time() - start;
			}
		}
	} else {
		GtkWidget *widget = &wrapper->parent_instance;
		GtkWidget *child = gtk_widget_get_first_child(widget);
		while (child) {
			gtk_widget_snapshot_child(widget, child, snapshot);
			child = gtk_widget_get_next_sibling(child);
		}
	}
	if (effect_outer) {
		GskRenderNode *node = gtk_snapshot_free_to_node(snapshot);
		snapshot = effect_outer;
		if (node) {
			/* the method takes the node and returns one to append */
			jlong result = J__View__atlApplyRenderEffect(frame_env, wrapper->jobj, _INTPTR(node), wrapper->real_width, wrapper->real_height);
			if ((*frame_env)->ExceptionCheck(frame_env)) {
				atl_callback_exception(frame_env);
				result = 0;
			}
			if (result) {
				gtk_snapshot_append_node(snapshot, _PTR(result));
				gsk_render_node_unref(_PTR(result));
			}
		}
	}
	if (clip) {
		gtk_snapshot_pop(snapshot);
	}

	(*frame_env)->PopLocalFrame(frame_env, NULL);
	snapshot_in_progress--;
	if (draw_stats > 0 && !snapshot_in_progress)
		draw_stats_print();
}

/*
 * A view that left the window keeps no recording: its nodes held the textures of what it drew
 * (the last frames of its TextureViews and SurfaceViews, with their buffers) until the view was
 * collected, and a view that is shown again records itself anew anyway.
 */
static void wrapper_widget_unrealize(GtkWidget *widget)
{
	wrapper_widget_clear_recording(WRAPPER_WIDGET(widget));
	GTK_WIDGET_CLASS(wrapper_widget_parent_class)->unrealize(widget);
}

static void wrapper_widget_class_init(WrapperWidgetClass *class)
{
	GObjectClass *object_class = G_OBJECT_CLASS(class);
	GtkWidgetClass *widget_class = GTK_WIDGET_CLASS(class);

	object_class->dispose = wrapper_widget_dispose;

	widget_class->get_request_mode = wrapper_widget_get_request_mode;
	widget_class->measure = wrapper_widget_measure;
	widget_class->size_allocate = wrapper_widget_allocate;
	widget_class->snapshot = wrapper_widget_snapshot;
	widget_class->unrealize = wrapper_widget_unrealize;

	object_class->set_property = wrapper_widget_set_property;
	object_class->get_property = wrapper_widget_get_property;

	// According to testing, these properties are not evaluated till we open the GtkInspector
	wrapper_widget_properties[ATL_ID] = g_param_spec_string("ATL-id", "ATL: ID", "ID of the component", "", G_PARAM_READABLE);
	wrapper_widget_properties[ATL_ID_NAME] = g_param_spec_string("ATL-id-name", "ATL: ID name", "Name of the ID of the component", "", G_PARAM_READABLE);
	wrapper_widget_properties[ATL_CLASS_NAME] = g_param_spec_string("ATL-class-name", "ATL: Class name", "Name of the class of the component", "", G_PARAM_READABLE);
	wrapper_widget_properties[ATL_SUPER_CLASS_NAMES] = g_param_spec_string("ATL-superclasses-names", "ATL: Super classes names", "Names of all the superclasses of the component class", "", G_PARAM_READABLE);

	g_object_class_install_properties(object_class, N_PROPERTIES, wrapper_widget_properties);
}

GtkWidget *wrapper_widget_new(void)
{
	return g_object_new(wrapper_widget_get_type(), NULL);
}

void wrapper_widget_set_child(WrapperWidget *parent, GtkWidget *child) // TODO: make sure there can only be one child
{
	gtk_widget_insert_before(child, GTK_WIDGET(parent), NULL);
	parent->child = child;
	parent->draw_dirty = TRUE;
}

static guint queue_queue_redraw(GtkWidget *widget)
{
	atl_widget_queue_draw(widget);
	g_object_unref(widget);
	return G_SOURCE_REMOVE;
}

void wrapper_widget_queue_draw(WrapperWidget *wrapper)
{
	wrapper->draw_dirty = TRUE;
	if (wrapper->have_custom_draw_method) {
		/* schedule the call to gtk_widget_queue_draw for a future event loop pass in case we're currently inside the snapshot */
		/* GTK+ uses G_PRIORITY_HIGH_IDLE + 10 for resizing operations, and G_PRIORITY_HIGH_IDLE + 20 for redrawing operations. */
		g_idle_add_full(G_PRIORITY_HIGH_IDLE + 20, G_SOURCE_FUNC(queue_queue_redraw), g_object_ref(wrapper), NULL);
	}

	if (wrapper->child) {
		atl_widget_queue_draw(wrapper->child);
	}
	if (wrapper->have_custom_computeScroll) {
		atl_safe_gtk_widget_queue_allocate(GTK_WIDGET(wrapper));
	}
}

static bool on_click(GtkGestureClick *gesture, int n_press, double x, double y, jobject this)
{
	JNIEnv *env = get_jni_env();

	bool ret = J__View__performClick(env, this);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);

	return ret;
}

#define KEYCODE_0             7 /* KEYCODE_[1-9] = [8-16] */
#define KEYCODE_DPAD_UP       19
#define KEYCODE_DPAD_DOWN     20
#define KEYCODE_DPAD_LEFT     21
#define KEYCODE_DPAD_RIGHT    22
#define KEYCODE_A             29 /* KEYCODE_[B-Z] = [30-54] */
#define KEYCODE_COMMA         55
#define KEYCODE_PERIOD        56
#define KEYCODE_TAB           61
#define KEYCODE_SPACE         62
#define KEYCODE_ENTER         66
#define KEYCODE_DEL           67
#define KEYCODE_GRAVE         68
#define KEYCODE_MINUS         69
#define KEYCODE_EQUALS        70
#define KEYCODE_LEFT_BRACKET  71
#define KEYCODE_RIGHT_BRACKET 72
#define KEYCODE_BACKSLASH     73
#define KEYCODE_SEMICOLON     74
#define KEYCODE_APOSTROPHE    75
#define KEYCODE_SLASH         76
#define KEYCODE_AT            77
#define KEYCODE_PLUS          81
#define KEYCODE_PAGE_UP       92
#define KEYCODE_PAGE_DOWN     93
#define KEYCODE_ESCAPE        111
#define KEYCODE_FORWARD_DEL   112
#define KEYCODE_MOVE_HOME     122
#define KEYCODE_MOVE_END      123
#define KEYCODE_INSERT        124
#define KEYCODE_F1            131 /* KEYCODE_F[2-12] = [132-142] */
#define KEYCODE_NUMPAD_0      144 /* KEYCODE_NUMPAD_[1-9] = [145-153] */

static int map_key_code(int key_code)
{
	if (key_code >= GDK_KEY_0 && key_code <= GDK_KEY_9)
		return key_code - GDK_KEY_0 + KEYCODE_0;
	if (key_code >= GDK_KEY_a && key_code <= GDK_KEY_z)
		return key_code - GDK_KEY_a + KEYCODE_A;
	else if (key_code >= GDK_KEY_A && key_code <= GDK_KEY_Z)
		return key_code - GDK_KEY_A + KEYCODE_A;
	else if (key_code >= GDK_KEY_F1 && key_code <= GDK_KEY_F12)
		return key_code - GDK_KEY_F1 + KEYCODE_F1;
	else if (key_code >= GDK_KEY_KP_0 && key_code <= GDK_KEY_KP_9)
		return key_code - GDK_KEY_KP_0 + KEYCODE_NUMPAD_0;
	switch (key_code) {
		case GDK_KEY_Up:
			return KEYCODE_DPAD_UP;
		case GDK_KEY_Down:
			return KEYCODE_DPAD_DOWN;
		case GDK_KEY_Left:
			return KEYCODE_DPAD_LEFT;
		case GDK_KEY_Right:
			return KEYCODE_DPAD_RIGHT;
		case GDK_KEY_comma:
			return KEYCODE_COMMA;
		case GDK_KEY_period:
			return KEYCODE_PERIOD;
		case GDK_KEY_Tab:
			return KEYCODE_TAB;
		case GDK_KEY_space:
			return KEYCODE_SPACE;
		case GDK_KEY_Return:
			return KEYCODE_ENTER;
		case GDK_KEY_BackSpace:
			return KEYCODE_DEL;
		case GDK_KEY_grave:
			return KEYCODE_GRAVE;
		case GDK_KEY_minus:
			return KEYCODE_MINUS;
		case GDK_KEY_equal:
			return KEYCODE_EQUALS;
		case GDK_KEY_bracketleft:
			return KEYCODE_LEFT_BRACKET;
		case GDK_KEY_bracketright:
			return KEYCODE_RIGHT_BRACKET;
		case GDK_KEY_backslash:
			return KEYCODE_BACKSLASH;
		case GDK_KEY_semicolon:
			return KEYCODE_SEMICOLON;
		case GDK_KEY_apostrophe:
			return KEYCODE_APOSTROPHE;
		case GDK_KEY_slash:
			return KEYCODE_SLASH;
		case GDK_KEY_at:
			return KEYCODE_AT;
		case GDK_KEY_plus:
			return KEYCODE_PLUS;
		case GDK_KEY_Page_Up:
			return KEYCODE_PAGE_UP;
		case GDK_KEY_Page_Down:
			return KEYCODE_PAGE_DOWN;
		case GDK_KEY_Escape:
			return KEYCODE_ESCAPE;
		case GDK_KEY_Delete:
			return KEYCODE_FORWARD_DEL;
		case GDK_KEY_Home:
			return KEYCODE_MOVE_HOME;
		case GDK_KEY_End:
			return KEYCODE_MOVE_END;
		case GDK_KEY_Insert:
			return KEYCODE_INSERT;
		default:
			return key_code;
	}
}

#define META_SHIFT_ON     (1 << 0)
#define META_ALT_ON       (1 << 1)
#define META_CTRL_ON      (1 << 12)
#define META_META_ON      (1 << 16)
#define META_CAPS_LOCK_ON (1 << 20)

static int map_meta_state(GdkModifierType state)
{
	int meta_state = 0;
	if (state & GDK_SHIFT_MASK)
		meta_state |= META_SHIFT_ON;
	if (state & GDK_CONTROL_MASK)
		meta_state |= META_CTRL_ON;
	if (state & GDK_META_MASK)
		meta_state |= META_META_ON;
	if (state & GDK_ALT_MASK)
		meta_state |= META_ALT_ON;
	if (state & GDK_LOCK_MASK)
		meta_state |= META_CAPS_LOCK_ON;
	return meta_state;
}

#define ACTION_DOWN 0
#define ACTION_UP   1

/* android_view_inputmethod_InputMethodManager.c */
gboolean atl_input_cursor_key_at_text_edge(GtkWidget *widget, guint keyval);

static gboolean on_key_pressed(GtkEventControllerKey *controller, guint keyval, guint keycode, GdkModifierType state, WrapperWidget *wrapper)
{
	JNIEnv *env = get_jni_env();

	if (atl_input_cursor_key_at_text_edge(GTK_WIDGET(wrapper), keyval))
		return TRUE;

	jobject key_event = J_new__KeyEvent(env, (jlong)0, (jlong)0, ACTION_DOWN, map_key_code(keyval), 0, map_meta_state(state));
	_SET_INT_FIELD(key_event, "unicodeValue", gdk_keyval_to_unicode(keyval));
	_SET_INT_FIELD(key_event, "mSource", 0x101); // InputDevice.SOURCE_KEYBOARD
	_SET_INT_FIELD(key_event, "mFlags", 0x2 | 0x4); // FLAG_SOFT_KEYBOARD | FLAG_KEEP_TOUCH_MODE
	gboolean ret = J__View__dispatchKeyEvent(env, wrapper->jobj, key_event);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	return ret;
}

static gboolean on_key_released(GtkEventControllerKey *controller, guint keyval, guint keycode, GdkModifierType state, WrapperWidget *wrapper)
{
	JNIEnv *env = get_jni_env();

	if (atl_input_cursor_key_at_text_edge(GTK_WIDGET(wrapper), keyval))
		return TRUE;

	jobject key_event = J_new__KeyEvent(env, (jlong)0, (jlong)0, ACTION_UP, map_key_code(keyval), 0, map_meta_state(state));
	_SET_INT_FIELD(key_event, "unicodeValue", gdk_keyval_to_unicode(keyval));
	_SET_INT_FIELD(key_event, "mSource", 0x101); // InputDevice.SOURCE_KEYBOARD
	_SET_INT_FIELD(key_event, "mFlags", 0x2 | 0x4); // FLAG_SOFT_KEYBOARD | FLAG_KEEP_TOUCH_MODE
	gboolean ret = J__View__dispatchKeyEvent(env, wrapper->jobj, key_event);
	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	return ret;
}

GtkWidget *currently_unmapping = NULL;

static void root_changed_cb(WrapperWidget *wrapper, GParamSpec *pspec, gpointer user_data)
{
	GtkRoot *root = gtk_widget_get_root(GTK_WIDGET(wrapper));
	JNIEnv *env = get_jni_env();

	if (root) {
		J__View__atlDispatchAttachedToWindow(env, wrapper->jobj);
	} else {
		currently_unmapping = wrapper->child;
		J__View__atlDispatchDetachedFromWindow(env, wrapper->jobj);
	}

	if ((*env)->ExceptionCheck(env))
		atl_callback_exception(env);
	if (!root)
		currently_unmapping = NULL;
}

void wrapper_widget_set_jobject(WrapperWidget *wrapper, JNIEnv *env, jobject jobj)
{
	JavaVM *jvm;
	(*env)->GetJavaVM(env, &jvm);
	wrapper->jvm = jvm;
	wrapper->jobj = _WEAK_REF(jobj);
	jmethodID on_draw_method = _METHOD(_CLASS(jobj), "onDraw", "(Landroid/graphics/Canvas;)V");
	jmethodID dispatch_draw_method = _METHOD(_CLASS(jobj), "dispatchDraw", "(Landroid/graphics/Canvas;)V");
	jmethodID draw_method = _METHOD(_CLASS(jobj), "draw", "(Landroid/graphics/Canvas;)V");
	if (on_draw_method != _CACHED_METHOD(View__onDraw) || draw_method != _CACHED_METHOD(View__draw) || dispatch_draw_method != _CACHED_METHOD(View__dispatchDraw)) {
		wrapper->have_custom_draw_method = true;
		wrapper->canvas = _REF(J_new__GskCanvas(env, 0));
	}

	jmethodID performClick_method = _METHOD(_CLASS(jobj), "performClick", "()Z");
	if (performClick_method != _CACHED_METHOD(View__performClick)) {
		GtkEventController *controller = GTK_EVENT_CONTROLLER(gtk_gesture_click_new());

		g_signal_connect(controller, "released", G_CALLBACK(on_click), wrapper->jobj);
		gtk_widget_add_controller(GTK_WIDGET(wrapper), controller);
		widget_set_needs_allocation(wrapper->child);
	}

	jmethodID ontouchevent_method = _METHOD(_CLASS(jobj), "onTouchEvent", "(Landroid/view/MotionEvent;)Z");
	jmethodID dispatchtouchevent_method = _METHOD(_CLASS(jobj), "dispatchTouchEvent", "(Landroid/view/MotionEvent;)Z");
	wrapper->custom_dispatch_touch = (dispatchtouchevent_method != _CACHED_METHOD(View__dispatchTouchEvent) && dispatchtouchevent_method != _CACHED_METHOD(ViewGroup__dispatchTouchEvent));
	if (ontouchevent_method != _CACHED_METHOD(View__onTouchEvent) || wrapper->custom_dispatch_touch) {
		_setOnTouchListener(env, jobj, GTK_WIDGET(wrapper));
	}

	jmethodID computeScroll_method = _METHOD(_CLASS(jobj), "computeScroll", "()V");
	if (computeScroll_method != _CACHED_METHOD(View__computeScroll)) {
		wrapper->have_custom_computeScroll = true;
	}

	jmethodID dispatch_key_event_method = _METHOD(_CLASS(jobj), "dispatchKeyEvent", "(Landroid/view/KeyEvent;)Z");
	jmethodID on_key_down_method = _METHOD(_CLASS(jobj), "onKeyDown", "(ILandroid/view/KeyEvent;)Z");
	if (dispatch_key_event_method != _CACHED_METHOD(View__dispatchKeyEvent) || on_key_down_method != _CACHED_METHOD(View__onKeyDown)) {
		GtkEventController *controller = GTK_EVENT_CONTROLLER(gtk_event_controller_key_new());
		g_signal_connect(controller, "key-pressed", G_CALLBACK(on_key_pressed), wrapper);
		g_signal_connect(controller, "key-released", G_CALLBACK(on_key_released), wrapper);
		gtk_widget_add_controller(GTK_WIDGET(wrapper), controller);
		gtk_widget_set_focusable(GTK_WIDGET(wrapper), TRUE);
	}
	g_signal_connect(wrapper, "notify::root", G_CALLBACK(root_changed_cb), NULL);
}

void wrapper_widget_set_layout_params(WrapperWidget *wrapper, int width, int height)
{
	wrapper->layout_width = width;
	wrapper->layout_height = height;
}

void wrapper_widget_set_background(WrapperWidget *wrapper, GdkPaintable *paintable)
{
	/* draw() draws a background widget that may not have been there before */
	if (!paintable != !wrapper->background)
		wrapper->draw_dirty = TRUE;
	if (!paintable) {
		if (wrapper->background) {
			gtk_widget_unparent(wrapper->background);
			wrapper->background = NULL;
		}
		return;
	}
	if (!wrapper->background) {
		wrapper->background = gtk_picture_new();
		/* like Android, the background fills the view, whatever its intrinsic size */
		gtk_picture_set_content_fit(GTK_PICTURE(wrapper->background), GTK_CONTENT_FIT_FILL);
		gtk_widget_insert_after(wrapper->background, GTK_WIDGET(wrapper), NULL);
	}
	gtk_picture_set_paintable(GTK_PICTURE(wrapper->background), paintable);
}

static gboolean on_touch_event_consume(GtkEventControllerLegacy *controller, GdkEvent *event)
{
	switch (gdk_event_get_event_type(event)) {
		case GDK_BUTTON_PRESS:
		case GDK_TOUCH_BEGIN:
		case GDK_BUTTON_RELEASE:
		case GDK_TOUCH_END:
		case GDK_MOTION_NOTIFY:
		case GDK_TOUCH_UPDATE:
			return TRUE;
		default:
			return FALSE;
	}
}

// Add default on touch listener, which just consumes all events to prevent bubbling to the parent
void wrapper_widget_consume_touch_events(WrapperWidget *wrapper)
{
	GtkEventController *old_controller = g_object_get_data(G_OBJECT(wrapper), "on_touch_listener");
	if (old_controller)
		return;
	GtkEventController *controller = GTK_EVENT_CONTROLLER(gtk_event_controller_legacy_new());
	g_signal_connect(controller, "event", G_CALLBACK(on_touch_event_consume), NULL);
	gtk_widget_add_controller(GTK_WIDGET(wrapper), controller);
	g_object_set_data(G_OBJECT(wrapper), "on_touch_listener", controller);
}

// ComposeUI layouts need to know when to redraw native widgets. There is no way in GTK to get
// notified about invalidations on specific widgets, but we get that global invalidation from the
// frame clock. Just flag it as invalidated on every global invalidation. The redraw will be a
// no-op in GTK anyway if redraw was not needed for the specific widget.
static void on_paint(GdkFrameClock *self, WrapperWidget *wrapper)
{
	JNIEnv *env = get_jni_env();
	J__View__propagateInvalidation(env, wrapper->jobj);
}

static void on_realize(GtkWidget *wrapper, gpointer user_data)
{
	GdkFrameClock *clock = gtk_widget_get_frame_clock(wrapper);
	g_signal_connect(clock, "paint", G_CALLBACK(on_paint), wrapper);
}

static void on_unrealize(GtkWidget *wrapper, gpointer user_data)
{
	GdkFrameClock *clock = gtk_widget_get_frame_clock(wrapper);
	g_signal_handlers_disconnect_by_data(clock, wrapper);
}

void wrapper_widget_register_invalidation_listener(WrapperWidget *wrapper)
{
	g_signal_connect(wrapper, "realize", G_CALLBACK(on_realize), NULL);
	g_signal_connect(wrapper, "unrealize", G_CALLBACK(on_unrealize), NULL);
}

void wrapper_widget_zoom_gtk_child(WrapperWidget *wrapper)
{
	double scale = atl_display_scale();
	wrapper->child_zoom = scale != 1 ? scale : 0;
	gtk_widget_queue_resize(GTK_WIDGET(wrapper));
}
