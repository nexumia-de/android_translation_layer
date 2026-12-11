#include <math.h>

#include <gsk/gsk.h>

#include "../defines.h"

#include "../generated_headers/android_graphics_Path.h"
#include "path_refs.h"

/*
 * GskPath's reference count is not atomic (gsk_path_ref() is a plain increment), and
 * a Path's GskPath is released wherever the app drops it: on the finalizer thread, on
 * a worker that resets the Path. So the count of a Path object's GskPath is changed
 * only here and under one lock, and that GskPath is never handed to GTK, whose render
 * nodes would take and drop references without the lock: GTK gets atl_path_for_gtk().
 */
static GMutex path_ref_mutex;

GskPath *atl_path_ref(GskPath *path)
{
	g_mutex_lock(&path_ref_mutex);
	gsk_path_ref(path);
	g_mutex_unlock(&path_ref_mutex);
	return path;
}

void atl_path_unref(GskPath *path)
{
	g_mutex_lock(&path_ref_mutex);
	gsk_path_unref(path);
	g_mutex_unlock(&path_ref_mutex);
}

static GskPath *path_copy(GskPath *path)
{
	GskPathBuilder *builder = gsk_path_builder_new();
	gsk_path_builder_add_path(builder, path);
	return gsk_path_builder_free_to_path(builder);
}

extern GThread *main_thread_id;

#define GTK_PATHS_MAX 2048
/*
 * Main thread only, each in two generations (the current one and the one before):
 * gtk_paths:   Path object's GskPath (referenced, so that its address is not reused) -> its copy for GTK
 * gtk_content: copy for GTK, found by content -> how often that content was asked for before
 *
 * An app that builds a Path again in every frame (Compose does, for every shape it
 * records) gets the same copy for the same content, so GTK sees the same GskPath in
 * every frame: it finds the fill in its cache and sees that nothing changed there.
 * A path that changes in every frame has a new content every time and stays out of
 * GTK's cache (see android_atl_GskCanvas.c).
 */
static GHashTable *gtk_paths, *gtk_paths_old;
static GHashTable *gtk_content, *gtk_content_old;

static gboolean hash_path_op(GskPathOperation op, const graphene_point_t *pts, gsize n_pts, float weight, gpointer data);

static guint path_content_hash(gconstpointer path)
{
	guint64 hash = 0xcbf29ce484222325;
	gsk_path_foreach((GskPath *)path, GSK_PATH_FOREACH_ALLOW_QUAD | GSK_PATH_FOREACH_ALLOW_CUBIC | GSK_PATH_FOREACH_ALLOW_CONIC, hash_path_op, &hash);
	return (guint)(hash ^ (hash >> 32));
}

static gboolean path_content_equal(gconstpointer a, gconstpointer b)
{
	return gsk_path_equal(a, b);
}

/* the entry of key in the current generation, moved there from the one before if needed */
static gboolean generations_lookup(GHashTable **current, GHashTable **old, GHashTable *(*new_table)(void), gconstpointer key, gpointer *value)
{
	gpointer old_key;
	if (!*current)
		*current = new_table();
	if (g_hash_table_lookup_extended(*current, key, NULL, value))
		return TRUE;
	if (*old && g_hash_table_steal_extended(*old, key, &old_key, value)) {
		g_hash_table_insert(*current, old_key, *value);
		return TRUE;
	}
	return FALSE;
}

static void generations_insert(GHashTable **current, GHashTable **old, GHashTable *(*new_table)(void), gpointer key, gpointer value)
{
	if (g_hash_table_size(*current) >= GTK_PATHS_MAX) {
		g_clear_pointer(old, g_hash_table_unref);
		*old = *current;
		*current = new_table();
	}
	g_hash_table_insert(*current, key, value);
}

/* a value of gtk_paths: the copy, with bit 0 set once its content was asked for twice */
#define PATH_SEEN_TWICE ((gsize)1)

static void gtk_paths_value_unref(gpointer value)
{
	gsk_path_unref((GskPath *)(GPOINTER_TO_SIZE(value) & ~PATH_SEEN_TWICE));
}

static GHashTable *gtk_paths_new(void)
{
	return g_hash_table_new_full(NULL, NULL, (GDestroyNotify)atl_path_unref, gtk_paths_value_unref);
}

static GHashTable *gtk_content_new(void)
{
	return g_hash_table_new_full(path_content_hash, path_content_equal, (GDestroyNotify)gsk_path_unref, NULL);
}

/*
 * The path to give to GTK for a Path object's GskPath: a new reference to a copy that
 * only the calling thread and the nodes it builds reference. Release it with
 * gsk_path_unref() on the same thread.
 *
 * With always == FALSE the result is NULL for a content seen for the first time (and
 * on other threads than the main thread): the caller then draws the path without
 * GTK's cache.
 */
GskPath *atl_path_for_gtk(GskPath *path, gboolean always)
{
	if (g_thread_self() != main_thread_id)
		return always ? path_copy(path) : NULL;

	gpointer value, key, count;
	GskPath *copy;
	if (generations_lookup(&gtk_paths, &gtk_paths_old, gtk_paths_new, path, &value)) {
		copy = (GskPath *)(GPOINTER_TO_SIZE(value) & ~PATH_SEEN_TWICE);
		if (GPOINTER_TO_SIZE(value) & PATH_SEEN_TWICE)
			return gsk_path_ref(copy);
	} else {
		/* a new Path object: is its content known? */
		if (!gtk_content)
			gtk_content = gtk_content_new();
		if (g_hash_table_lookup_extended(gtk_content, path, &key, NULL)) {
			copy = key;
		} else if (gtk_content_old && g_hash_table_steal_extended(gtk_content_old, path, &key, &count)) {
			copy = key;
			generations_insert(&gtk_content, &gtk_content_old, gtk_content_new, copy, count);
		} else {
			copy = path_copy(path);
			generations_insert(&gtk_content, &gtk_content_old, gtk_content_new, copy, GUINT_TO_POINTER(0));
		}
		generations_insert(&gtk_paths, &gtk_paths_old, gtk_paths_new, atl_path_ref(path), gsk_path_ref(copy));
	}
	/* asked for before? An entry that left both generations of gtk_content counts as new. */
	gboolean seen = generations_lookup(&gtk_content, &gtk_content_old, gtk_content_new, copy, &count) && GPOINTER_TO_UINT(count);
	if (seen) {
		g_hash_table_insert(gtk_paths, atl_path_ref(path), GSIZE_TO_POINTER(GPOINTER_TO_SIZE(gsk_path_ref(copy)) | PATH_SEEN_TWICE));
	} else {
		if (g_hash_table_contains(gtk_content, copy))
			g_hash_table_insert(gtk_content, gsk_path_ref(copy), GUINT_TO_POINTER(1));
		else
			generations_insert(&gtk_content, &gtk_content_old, gtk_content_new, gsk_path_ref(copy), GUINT_TO_POINTER(1));
	}
	return seen || always ? gsk_path_ref(copy) : NULL;
}

JNIEXPORT jlong JNICALL Java_android_graphics_Path_native_1create_1builder(JNIEnv *env, jclass this, jlong path_ptr, jlong builder_ptr)
{
	GskPathBuilder *builder = _PTR(builder_ptr);
	if (!builder)
		builder = gsk_path_builder_new();
	if (path_ptr) {
		GskPath *path = _PTR(path_ptr);
		gsk_path_builder_add_path(builder, path);
		atl_path_unref(path);
	}
	return _INTPTR(builder);
}

JNIEXPORT jlong JNICALL Java_android_graphics_Path_native_1create_1path(JNIEnv *env, jclass this, jlong builder_ptr)
{
	GskPathBuilder *builder = _PTR(builder_ptr);
	if (!builder)
		builder = gsk_path_builder_new();
	return _INTPTR(gsk_path_builder_to_path(builder));
}

JNIEXPORT jlong JNICALL Java_android_graphics_Path_native_1ref_1path(JNIEnv *env, jclass this, jlong path_ptr)
{
	return _INTPTR(atl_path_ref(_PTR(path_ptr)));
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1reset(JNIEnv *env, jclass this, jlong path_ptr, jlong builder_ptr)
{
	if (path_ptr)
		atl_path_unref(_PTR(path_ptr));
	if (builder_ptr)
		gsk_path_builder_unref(_PTR(builder_ptr));
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1close(JNIEnv *env, jclass this, jlong builder_ptr)
{
	gsk_path_builder_close(_PTR(builder_ptr));
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1move_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x, jfloat y)
{
	gsk_path_builder_move_to(_PTR(builder_ptr), x, y);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1line_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x, jfloat y)
{
	gsk_path_builder_line_to(_PTR(builder_ptr), x, y);
}

/* translated to gsk_path_builder_svg_arc_to, maybe there are more performant ways to implement this? */
void Java_android_graphics_Path_native_1arc_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom,
                                                jfloat start_angle_deg, jfloat sweep_angle_deg, jboolean force_move_to)
{
	GskPathBuilder *builder = _PTR(builder_ptr);

	/* compute ellipse center and radii */
	const graphene_point_t center = GRAPHENE_POINT_INIT((left + right) / 2.0,
	                                                    (top + bottom) / 2.0);
	const double rx = fabs(right - left) / 2.0;
	const double ry = fabs(bottom - top) / 2.0;

	/* like Android, a sweep of 360 degrees or more is a full ellipse */
	if (sweep_angle_deg > 360.0)
		sweep_angle_deg = 360.0;
	else if (sweep_angle_deg < -360.0)
		sweep_angle_deg = -360.0;

	/* split arcs over 180 degrees in two: an SVG arc between two points that
	 * are (nearly) the same is dropped or ends up on the wrong ellipse */
	const int segments = fabs(sweep_angle_deg) > 180.0 ? 2 : 1;

	/* compute points on the ellipse from angles */
	const double start_angle = DEG2RAD(start_angle_deg);

	graphene_point_t p1;
	graphene_point_init(&p1,
	                    center.x + rx * cos(start_angle),
	                    center.y + ry * sin(start_angle));

	/* handle force_move_to */
	if (force_move_to)
		gsk_path_builder_move_to(builder, p1.x, p1.y);
	else if (!graphene_point_equal(gsk_path_builder_get_current_point(builder), &p1))
		gsk_path_builder_line_to(builder, p1.x, p1.y);

	const gboolean sweep_flag = (sweep_angle_deg > 0.0);

	for (int i = 1; i <= segments; i++) {
		const double end_angle = DEG2RAD(start_angle_deg + sweep_angle_deg * i / segments);
		graphene_point_t p2;
		graphene_point_init(&p2,
		                    center.x + rx * cos(end_angle),
		                    center.y + ry * sin(end_angle));
		gsk_path_builder_svg_arc_to(builder, rx, ry, 0.0, FALSE, sweep_flag, p2.x, p2.y);
	}
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1cubic_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x1, jfloat y1, jfloat x2, jfloat y2, jfloat x3, jfloat y3)
{
	gsk_path_builder_cubic_to(_PTR(builder_ptr), x1, y1, x2, y2, x3, y3);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1quad_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x1, jfloat y1, jfloat x2, jfloat y2)
{
	gsk_path_builder_quad_to(_PTR(builder_ptr), x1, y1, x2, y2);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1rel_1move_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x, jfloat y)
{
	gsk_path_builder_rel_move_to(_PTR(builder_ptr), x, y);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1rel_1line_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x, jfloat y)
{
	gsk_path_builder_rel_line_to(_PTR(builder_ptr), x, y);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1rel_1cubic_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x1, jfloat y1, jfloat x2, jfloat y2, jfloat x3, jfloat y3)
{
	gsk_path_builder_rel_cubic_to(_PTR(builder_ptr), x1, y1, x2, y2, x3, y3);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1rel_1quad_1to(JNIEnv *env, jclass this, jlong builder_ptr, jfloat x1, jfloat y1, jfloat x2, jfloat y2)
{
	gsk_path_builder_rel_quad_to(_PTR(builder_ptr), x1, y1, x2, y2);
}

struct path_foreach_data {
	GskPathBuilder *builder;
	graphene_matrix_t *matrix;
	graphene_point_t tmp_pts[4];
};
static gboolean path_foreach_transform(GskPathOperation op, const graphene_point_t *pts, gsize n_pts, float weight, gpointer user_data)
{
	struct path_foreach_data *data = user_data;
	for (gsize i = 0; i < n_pts; i++) {
		graphene_matrix_transform_point(data->matrix, &pts[i], &data->tmp_pts[i]);
	}
	switch (op) {
		case GSK_PATH_MOVE:
			gsk_path_builder_move_to(data->builder, data->tmp_pts[0].x, data->tmp_pts[0].y);
			break;
		case GSK_PATH_CLOSE:
			gsk_path_builder_close(data->builder);
			break;
		case GSK_PATH_LINE:
			gsk_path_builder_line_to(data->builder, data->tmp_pts[1].x, data->tmp_pts[1].y);
			break;
		case GSK_PATH_QUAD:
			gsk_path_builder_quad_to(data->builder, data->tmp_pts[1].x, data->tmp_pts[1].y, data->tmp_pts[2].x, data->tmp_pts[2].y);
			break;
		case GSK_PATH_CUBIC:
			gsk_path_builder_cubic_to(data->builder, data->tmp_pts[1].x, data->tmp_pts[1].y, data->tmp_pts[2].x, data->tmp_pts[2].y, data->tmp_pts[3].x, data->tmp_pts[3].y);
			break;
		case GSK_PATH_CONIC:
			gsk_path_builder_conic_to(data->builder, data->tmp_pts[1].x, data->tmp_pts[1].y, data->tmp_pts[2].x, data->tmp_pts[2].y, weight);
			break;
	}
	return TRUE;
}

void Java_android_graphics_Path_native_1add_1arc(JNIEnv *env, jclass this, jlong builder_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom,
                                                 jfloat start_angle_deg, jfloat sweep_angle_deg)
{
	GskPathBuilder *builder = _PTR(builder_ptr);
	GskPath *path;
	GskPathBuilder *arc_builder = gsk_path_builder_new();
	Java_android_graphics_Path_native_1arc_1to(env, this, _INTPTR(arc_builder), left, top, right, bottom, start_angle_deg, sweep_angle_deg, true);
	path = gsk_path_builder_free_to_path(arc_builder);
	gsk_path_builder_add_path(builder, path);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1add_1path(JNIEnv *env, jclass this, jlong builder_ptr, jlong path_ptr, jlong matrix_ptr)
{
	GskPathBuilder *builder = _PTR(builder_ptr);
	GskPath *path = _PTR(path_ptr);
	graphene_matrix_t *matrix = (graphene_matrix_t *)_PTR(matrix_ptr);
	if (graphene_matrix_is_identity(matrix)) {
		gsk_path_builder_add_path(builder, path);
	} else {
		struct path_foreach_data data = {
			.builder = builder,
			.matrix = matrix,
		};
		gsk_path_foreach(path, GSK_PATH_FOREACH_ALLOW_QUAD | GSK_PATH_FOREACH_ALLOW_CUBIC | GSK_PATH_FOREACH_ALLOW_CONIC, path_foreach_transform, &data);
	}
}

JNIEXPORT jlong JNICALL Java_android_graphics_Path_native_1transform(JNIEnv *env, jclass this, jlong path_ptr, jlong matrix_ptr)
{
	GskPath *path = _PTR(path_ptr);
	graphene_matrix_t *matrix = (graphene_matrix_t *)_PTR(matrix_ptr);
	struct path_foreach_data data = {
		.builder = gsk_path_builder_new(),
		.matrix = matrix,
	};
	gsk_path_foreach(path, GSK_PATH_FOREACH_ALLOW_QUAD | GSK_PATH_FOREACH_ALLOW_CUBIC | GSK_PATH_FOREACH_ALLOW_CONIC, path_foreach_transform, &data);
	atl_path_unref(path);
	return _INTPTR(data.builder);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1add_1rect(JNIEnv *env, jclass this, jlong builder_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom)
{
	gsk_path_builder_add_rect(_PTR(builder_ptr), &GRAPHENE_RECT_INIT(left, top, right - left, bottom - top));
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1add_1round_1rect(JNIEnv *env, jclass this, jlong builder_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom, jfloatArray radii_jobj)
{
	jfloat *radii = (*env)->GetFloatArrayElements(env, radii_jobj, NULL);
	GskRoundedRect round_rect = {
		.bounds = GRAPHENE_RECT_INIT(left, top, right - left, bottom - top),
		.corner = {{radii[0], radii[1]}, {radii[2], radii[3]}, {radii[4], radii[5]}, {radii[6], radii[7]}},
	};
	(*env)->ReleaseFloatArrayElements(env, radii_jobj, radii, 0);
	gsk_path_builder_add_rounded_rect(_PTR(builder_ptr), &round_rect);
}

JNIEXPORT void JNICALL Java_android_graphics_Path_native_1get_1bounds(JNIEnv *env, jclass this, jlong path_ptr, jobject bounds)
{
	graphene_rect_t rect;
	gsk_path_get_bounds(_PTR(path_ptr), &rect);
	_SET_FLOAT_FIELD(bounds, "left", rect.origin.x);
	_SET_FLOAT_FIELD(bounds, "top", rect.origin.y);
	_SET_FLOAT_FIELD(bounds, "right", rect.origin.x + rect.size.width);
	_SET_FLOAT_FIELD(bounds, "bottom", rect.origin.y + rect.size.height);
}

JNIEXPORT jboolean JNICALL Java_android_graphics_Path_native_1contains(JNIEnv *env, jclass class, jlong path_ptr, jint fill_rule, jboolean inverse, jfloat x, jfloat y)
{
	return gsk_path_in_fill(_PTR(path_ptr), &GRAPHENE_POINT_INIT(x, y), fill_rule) ^ inverse;
}

static gboolean hash_path_op(GskPathOperation op, const graphene_point_t *pts, gsize n_pts, float weight, gpointer data)
{
	guint64 *hash = data;
	const guint8 *bytes = (const guint8 *)pts;
	*hash = (*hash ^ op) * 0x100000001b3;
	for (gsize i = 0; i < n_pts * sizeof(graphene_point_t); i++)
		*hash = (*hash ^ bytes[i]) * 0x100000001b3;
	if (op == GSK_PATH_CONIC) {
		bytes = (const guint8 *)&weight;
		for (gsize i = 0; i < sizeof(weight); i++)
			*hash = (*hash ^ bytes[i]) * 0x100000001b3;
	}
	return TRUE;
}

/* FNV-1a over the path's operations and points */
JNIEXPORT jlong JNICALL Java_android_graphics_Path_native_1content_1hash(JNIEnv *env, jclass class, jlong path_ptr)
{
	guint64 hash = 0xcbf29ce484222325;
	gsk_path_foreach(_PTR(path_ptr), GSK_PATH_FOREACH_ALLOW_QUAD | GSK_PATH_FOREACH_ALLOW_CUBIC | GSK_PATH_FOREACH_ALLOW_CONIC, hash_path_op, &hash);
	return (jlong)hash;
}

/*
 * Is the path one rectangle or one rounded rectangle with its sides along the axes (what
 * Path.addRect() and Path.addRoundRect() make, also after a translation or a scale)?
 *
 * GTK draws a fill, a clip or a mask with a path through an image of the path, and what such a
 * node contains through an image of its own; for rectangles and rounded rectangles it has nodes
 * its GPU renderer draws directly. Compose makes paths of them all the time: the outline of a
 * shape with unequal corners, a gradient over a whole card. In Bumble every card of the stack
 * was drawn into an image of its own size in every frame of a scroll for its rounded outline.
 */
struct shape_scan {
	int n_ops, n_lines, n_conics;
	gboolean closed, failed;
	graphene_point_t points[9]; // the start and the ends of the lines
	struct {
		graphene_point_t start, control, end;
	} conics[4];
};

static gboolean shape_scan_op(GskPathOperation op, const graphene_point_t *pts, gsize n_pts, float weight, gpointer user_data)
{
	struct shape_scan *scan = user_data;
	if (scan->closed) // a second contour
		scan->failed = TRUE;
	switch (op) {
		case GSK_PATH_MOVE:
			if (scan->n_ops)
				scan->failed = TRUE;
			scan->points[0] = pts[0];
			break;
		case GSK_PATH_LINE:
			if (scan->n_lines >= 8 || (pts[0].x != pts[1].x && pts[0].y != pts[1].y))
				scan->failed = TRUE;
			else
				scan->points[++scan->n_lines] = pts[1];
			break;
		case GSK_PATH_CONIC:
			if (scan->n_conics >= 4 || fabsf(weight - (float)M_SQRT1_2) > 0.001f) {
				scan->failed = TRUE;
			} else {
				scan->conics[scan->n_conics].start = pts[0];
				scan->conics[scan->n_conics].control = pts[1];
				scan->conics[scan->n_conics].end = pts[2];
				scan->n_conics++;
			}
			break;
		case GSK_PATH_CLOSE:
			if (pts[0].x != pts[1].x && pts[0].y != pts[1].y)
				scan->failed = TRUE;
			scan->closed = TRUE;
			break;
		default:
			scan->failed = TRUE;
			break;
	}
	scan->n_ops++;
	return !scan->failed;
}

enum atl_path_shape atl_path_get_shape(GskPath *path, GskRoundedRect *rect)
{
	struct shape_scan scan = {0};
	gsk_path_foreach(path, GSK_PATH_FOREACH_ALLOW_QUAD | GSK_PATH_FOREACH_ALLOW_CUBIC | GSK_PATH_FOREACH_ALLOW_CONIC, shape_scan_op, &scan);
	if (scan.failed || !scan.closed || (scan.n_conics != 0 && scan.n_conics != 4))
		return ATL_PATH_OTHER;

	/* the corners: of a rectangle the points themselves, of a rounded one the conics' control points */
	graphene_point_t corners[4];
	if (scan.n_conics == 0) {
		if (scan.n_lines == 4 && !graphene_point_equal(&scan.points[4], &scan.points[0]))
			return ATL_PATH_OTHER;
		if (scan.n_lines != 3 && scan.n_lines != 4)
			return ATL_PATH_OTHER;
		for (int i = 0; i < 4; i++)
			corners[i] = scan.points[i];
	} else {
		for (int i = 0; i < 4; i++)
			corners[i] = scan.conics[i].control;
	}
	float min_x = corners[0].x, max_x = corners[0].x, min_y = corners[0].y, max_y = corners[0].y;
	for (int i = 1; i < 4; i++) {
		min_x = MIN(min_x, corners[i].x);
		max_x = MAX(max_x, corners[i].x);
		min_y = MIN(min_y, corners[i].y);
		max_y = MAX(max_y, corners[i].y);
	}
	if (!(max_x > min_x) || !(max_y > min_y))
		return ATL_PATH_OTHER;
	/* each corner of the bounds once */
	int seen = 0;
	int corner_of[4]; // GskCorner of corners[i]
	for (int i = 0; i < 4; i++) {
		gboolean left = corners[i].x == min_x, top = corners[i].y == min_y;
		if ((!left && corners[i].x != max_x) || (!top && corners[i].y != max_y))
			return ATL_PATH_OTHER;
		corner_of[i] = top ? (left ? GSK_CORNER_TOP_LEFT : GSK_CORNER_TOP_RIGHT) : (left ? GSK_CORNER_BOTTOM_LEFT : GSK_CORNER_BOTTOM_RIGHT);
		seen |= 1 << corner_of[i];
	}
	if (seen != 0xf)
		return ATL_PATH_OTHER;
	rect->bounds = GRAPHENE_RECT_INIT(min_x, min_y, max_x - min_x, max_y - min_y);
	for (int i = 0; i < 4; i++)
		rect->corner[i] = GRAPHENE_SIZE_INIT(0, 0);
	if (scan.n_conics == 0)
		return ATL_PATH_RECT;

	/* the lines of a rounded rectangle run along its sides */
	for (int i = 0; i <= scan.n_lines; i++)
		if (scan.points[i].x != min_x && scan.points[i].x != max_x && scan.points[i].y != min_y && scan.points[i].y != max_y)
			return ATL_PATH_OTHER;
	gboolean rounded = FALSE;
	for (int i = 0; i < 4; i++) {
		const graphene_point_t *start = &scan.conics[i].start, *control = &scan.conics[i].control, *end = &scan.conics[i].end;
		/* a quarter of an ellipse: it arrives along one side and leaves along the other */
		gboolean along_x_first = start->y == control->y && end->x == control->x;
		gboolean along_y_first = start->x == control->x && end->y == control->y;
		if (!along_x_first && !along_y_first)
			return ATL_PATH_OTHER;
		float width = fabsf(start->x - control->x) + fabsf(end->x - control->x);
		float height = fabsf(start->y - control->y) + fabsf(end->y - control->y);
		if (width > max_x - min_x || height > max_y - min_y)
			return ATL_PATH_OTHER;
		rect->corner[corner_of[i]] = GRAPHENE_SIZE_INIT(width, height);
		if (width > 0 && height > 0)
			rounded = TRUE;
	}
	return rounded ? ATL_PATH_ROUNDED_RECT : ATL_PATH_RECT;
}
