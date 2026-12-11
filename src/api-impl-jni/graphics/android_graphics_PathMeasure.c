#include <gsk/gsk.h>

#include "../defines.h"

#include "../generated_headers/android_graphics_PathMeasure.h"

/*
 * android.graphics.PathMeasure works on one contour at a time, GskPathMeasure on a whole
 * path: the path is split into its contours when it is set, each a path of its own with its
 * measure. The contour paths belong to this object alone (see path_refs.h for why the
 * GskPath of a Path object is not kept).
 */
struct contour {
	GskPath *path;
	GskPathMeasure *measure;
	float length;
};

struct path_measure {
	GArray *contours; // struct contour
};

struct split {
	GArray *contours;
	GskPathBuilder *builder;
	gboolean force_closed;
	gboolean closed;
};

static void split_finish(struct split *split)
{
	if (!split->builder)
		return;
	if (split->force_closed && !split->closed)
		gsk_path_builder_close(split->builder);
	struct contour contour;
	contour.path = gsk_path_builder_free_to_path(split->builder);
	contour.measure = gsk_path_measure_new(contour.path);
	contour.length = gsk_path_measure_get_length(contour.measure);
	split->builder = NULL;
	if (contour.length > 0) {
		g_array_append_val(split->contours, contour);
	} else { // Android leaves out contours without length
		gsk_path_measure_unref(contour.measure);
		gsk_path_unref(contour.path);
	}
}

static gboolean split_op(GskPathOperation op, const graphene_point_t *pts, gsize n_pts, float weight, gpointer user_data)
{
	struct split *split = user_data;
	if (op == GSK_PATH_MOVE) {
		split_finish(split);
		split->builder = gsk_path_builder_new();
		split->closed = FALSE;
		gsk_path_builder_move_to(split->builder, pts[0].x, pts[0].y);
		return TRUE;
	}
	if (!split->builder)
		return TRUE;
	switch (op) {
		case GSK_PATH_CLOSE:
			gsk_path_builder_close(split->builder);
			split->closed = TRUE;
			break;
		case GSK_PATH_LINE:
			gsk_path_builder_line_to(split->builder, pts[1].x, pts[1].y);
			break;
		case GSK_PATH_QUAD:
			gsk_path_builder_quad_to(split->builder, pts[1].x, pts[1].y, pts[2].x, pts[2].y);
			break;
		case GSK_PATH_CUBIC:
			gsk_path_builder_cubic_to(split->builder, pts[1].x, pts[1].y, pts[2].x, pts[2].y, pts[3].x, pts[3].y);
			break;
		case GSK_PATH_CONIC:
			gsk_path_builder_conic_to(split->builder, pts[1].x, pts[1].y, pts[2].x, pts[2].y, weight);
			break;
		default:
			break;
	}
	return TRUE;
}

static struct contour *get_contour(jlong measure_ptr, jint index)
{
	struct path_measure *measure = _PTR(measure_ptr);
	if (!measure || index < 0 || index >= measure->contours->len)
		return NULL;
	return &g_array_index(measure->contours, struct contour, index);
}

JNIEXPORT jlong JNICALL Java_android_graphics_PathMeasure_native_1create(JNIEnv *env, jclass class, jlong path_ptr, jboolean force_closed)
{
	struct path_measure *measure = g_new0(struct path_measure, 1);
	measure->contours = g_array_new(FALSE, FALSE, sizeof(struct contour));
	struct split split = {.contours = measure->contours, .force_closed = force_closed};
	if (path_ptr)
		gsk_path_foreach(_PTR(path_ptr), GSK_PATH_FOREACH_ALLOW_QUAD | GSK_PATH_FOREACH_ALLOW_CUBIC | GSK_PATH_FOREACH_ALLOW_CONIC, split_op, &split);
	split_finish(&split);
	return _INTPTR(measure);
}

JNIEXPORT void JNICALL Java_android_graphics_PathMeasure_native_1free(JNIEnv *env, jclass class, jlong measure_ptr)
{
	struct path_measure *measure = _PTR(measure_ptr);
	for (guint i = 0; i < measure->contours->len; i++) {
		struct contour *contour = &g_array_index(measure->contours, struct contour, i);
		gsk_path_measure_unref(contour->measure);
		gsk_path_unref(contour->path);
	}
	g_array_unref(measure->contours);
	g_free(measure);
}

JNIEXPORT jfloat JNICALL Java_android_graphics_PathMeasure_native_1getLength(JNIEnv *env, jclass class, jlong measure_ptr, jint index)
{
	struct contour *contour = get_contour(measure_ptr, index);
	return contour ? contour->length : 0;
}

JNIEXPORT jboolean JNICALL Java_android_graphics_PathMeasure_native_1getPosTan(JNIEnv *env, jclass class, jlong measure_ptr, jint index, jfloat distance, jfloatArray pos_array, jfloatArray tan_array)
{
	struct contour *contour = get_contour(measure_ptr, index);
	if (!contour)
		return JNI_FALSE;
	/* like Android: a distance outside the contour is pinned to its ends */
	distance = CLAMP(distance, 0, contour->length);
	GskPathPoint point;
	if (!gsk_path_measure_get_point(contour->measure, distance, &point))
		return JNI_FALSE;
	if (pos_array) {
		graphene_point_t position;
		gsk_path_point_get_position(&point, contour->path, &position);
		jfloat pos[2] = {position.x, position.y};
		(*env)->SetFloatArrayRegion(env, pos_array, 0, 2, pos);
	}
	if (tan_array) {
		graphene_vec2_t tangent;
		/* at the end of the contour there is no curve ahead: the direction it arrived with */
		gsk_path_point_get_tangent(&point, contour->path, distance >= contour->length ? GSK_PATH_FROM_START : GSK_PATH_TO_END, &tangent);
		jfloat tan[2] = {graphene_vec2_get_x(&tangent), graphene_vec2_get_y(&tangent)};
		(*env)->SetFloatArrayRegion(env, tan_array, 0, 2, tan);
	}
	return JNI_TRUE;
}

struct append {
	GskPathBuilder *builder;
	gboolean skip_move;
};

static gboolean append_op(GskPathOperation op, const graphene_point_t *pts, gsize n_pts, float weight, gpointer user_data)
{
	struct append *append = user_data;
	switch (op) {
		case GSK_PATH_MOVE:
			if (!append->skip_move)
				gsk_path_builder_move_to(append->builder, pts[0].x, pts[0].y);
			append->skip_move = FALSE;
			break;
		case GSK_PATH_CLOSE:
			gsk_path_builder_close(append->builder);
			break;
		case GSK_PATH_LINE:
			gsk_path_builder_line_to(append->builder, pts[1].x, pts[1].y);
			break;
		case GSK_PATH_QUAD:
			gsk_path_builder_quad_to(append->builder, pts[1].x, pts[1].y, pts[2].x, pts[2].y);
			break;
		case GSK_PATH_CUBIC:
			gsk_path_builder_cubic_to(append->builder, pts[1].x, pts[1].y, pts[2].x, pts[2].y, pts[3].x, pts[3].y);
			break;
		case GSK_PATH_CONIC:
			gsk_path_builder_conic_to(append->builder, pts[1].x, pts[1].y, pts[2].x, pts[2].y, weight);
			break;
		default:
			break;
	}
	return TRUE;
}

JNIEXPORT jboolean JNICALL Java_android_graphics_PathMeasure_native_1getSegment(JNIEnv *env, jclass class, jlong measure_ptr, jint index, jfloat start, jfloat stop, jlong builder_ptr, jboolean start_with_move_to)
{
	struct contour *contour = get_contour(measure_ptr, index);
	if (!contour)
		return JNI_FALSE;
	start = MAX(start, 0);
	stop = MIN(stop, contour->length);
	if (!(start <= stop))
		return JNI_FALSE;
	GskPathPoint from, to;
	if (!gsk_path_measure_get_point(contour->measure, start, &from) || !gsk_path_measure_get_point(contour->measure, stop, &to))
		return JNI_FALSE;
	/* on a closed contour gsk_path_builder_add_segment() goes around the end when the second
	 * point is not after the first: an empty segment stays a point */
	GskPathBuilder *segment_builder = gsk_path_builder_new();
	if (start < stop) {
		gsk_path_builder_add_segment(segment_builder, contour->path, &from, &to);
	} else {
		graphene_point_t position;
		gsk_path_point_get_position(&from, contour->path, &position);
		gsk_path_builder_move_to(segment_builder, position.x, position.y);
	}
	GskPath *segment = gsk_path_builder_free_to_path(segment_builder);
	/* without a moveTo the segment goes on from the last point of dst */
	struct append append = {.builder = _PTR(builder_ptr), .skip_move = !start_with_move_to};
	gsk_path_foreach(segment, GSK_PATH_FOREACH_ALLOW_QUAD | GSK_PATH_FOREACH_ALLOW_CUBIC | GSK_PATH_FOREACH_ALLOW_CONIC, append_op, &append);
	gsk_path_unref(segment);
	return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL Java_android_graphics_PathMeasure_native_1isClosed(JNIEnv *env, jclass class, jlong measure_ptr, jint index)
{
	struct contour *contour = get_contour(measure_ptr, index);
	return contour && gsk_path_is_closed(contour->path);
}
