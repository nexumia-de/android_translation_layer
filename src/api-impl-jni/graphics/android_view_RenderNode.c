#include <gsk/gsk.h>
#include <gtk/gtk.h>

#include "../defines.h"

#include "node_patch.h"
#include "path_refs.h"
#include "../generated_headers/android_view_RenderNode.h"

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeCreateSnapshot(JNIEnv *env, jobject this)
{
	return _INTPTR(gtk_snapshot_new());
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeCreateNode(JNIEnv *env, jobject this, jlong snapshot_ptr)
{
	GskRenderNode *node = gtk_snapshot_free_to_node(GTK_SNAPSHOT(_PTR(snapshot_ptr)));
	if (!node)
		node = gsk_container_node_new(NULL, 0);
	return _INTPTR(node);
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativePatchNode(JNIEnv *env, jobject this, jlong node_ptr, jlongArray old_children, jlongArray new_children)
{
	GskRenderNode *old_node = _PTR(node_ptr);
	jsize n_children = (*env)->GetArrayLength(env, old_children);
	jlong *old_ptrs = (*env)->GetLongArrayElements(env, old_children, NULL);
	jlong *new_ptrs = (*env)->GetLongArrayElements(env, new_children, NULL);
	struct atl_node_patch patch = {
		.old_nodes = g_new(GskRenderNode *, n_children),
		.new_nodes = g_new(GskRenderNode *, n_children),
		.n_nodes = n_children,
	};
	for (jsize i = 0; i < n_children; i++) {
		patch.old_nodes[i] = _PTR(old_ptrs[i]);
		patch.new_nodes[i] = _PTR(new_ptrs[i]);
	}
	(*env)->ReleaseLongArrayElements(env, old_children, old_ptrs, JNI_ABORT);
	(*env)->ReleaseLongArrayElements(env, new_children, new_ptrs, JNI_ABORT);
	atl_node_patch_init(&patch);
	GskRenderNode *new_node = atl_node_patch_apply(old_node, &patch);
	atl_node_patch_clear(&patch);
	g_free(patch.old_nodes);
	g_free(patch.new_nodes);
	gsk_render_node_unref(old_node);
	return _INTPTR(new_node);
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeTransform(JNIEnv *env, jobject this, jlong node_ptr, jfloat scale_x, jfloat scale_y, jfloat translate_x, jfloat translate_y, jfloat rotate, jfloat pivot_x, jfloat pivot_y)
{
	GskRenderNode *node = _PTR(node_ptr);
	GskTransform *transform = NULL;
	GskRenderNode *transformed_node;
	transform = gsk_transform_translate(transform, &GRAPHENE_POINT_INIT(-pivot_x, -pivot_y));
	transform = gsk_transform_scale(transform, scale_x, scale_y);
	transform = gsk_transform_rotate(transform, rotate);
	transform = gsk_transform_translate(transform, &GRAPHENE_POINT_INIT(translate_x + pivot_x, translate_y + pivot_y));
	if (transform) {
		transformed_node = gsk_transform_node_new(node, transform);
		gsk_transform_unref(transform);
	} else {
		transformed_node = gsk_render_node_ref(node);
	}
	return _INTPTR(transformed_node);
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeClip(JNIEnv *env, jobject this, jlong node_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom)
{
	GskRenderNode *node = _PTR(node_ptr);
	GskRenderNode *clipped_node = gsk_clip_node_new(node, &GRAPHENE_RECT_INIT(left, top, right - left, bottom - top));
	gsk_render_node_unref(node);
	return _INTPTR(clipped_node);
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeClipRounded(JNIEnv *env, jobject this, jlong node_ptr, jfloat left, jfloat top, jfloat right, jfloat bottom, jfloat radius)
{
	GskRenderNode *node = _PTR(node_ptr);
	GskRoundedRect rect;
	gsk_rounded_rect_init_from_rect(&rect, &GRAPHENE_RECT_INIT(left, top, right - left, bottom - top), radius);
	GskRenderNode *clipped_node = gsk_rounded_clip_node_new(node, &rect);
	gsk_render_node_unref(node);
	return _INTPTR(clipped_node);
}

/* clips to an outline set with Outline.setPath(), e.g. a shape with only the top corners rounded */
JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeClipPath(JNIEnv *env, jobject this, jlong node_ptr, jlong path_ptr, jint fill_rule)
{
	GskRenderNode *node = _PTR(node_ptr);
	/* a rectangle or a rounded rectangle (Compose: a shape with unequal corners) is a clip GTK
	 * has; as a mask the whole layer was drawn into an image first, see atl_path_get_shape() */
	GskRoundedRect rect;
	enum atl_path_shape shape = atl_path_get_shape(_PTR(path_ptr), &rect);
	if (shape != ATL_PATH_OTHER) {
		GskRenderNode *clipped = shape == ATL_PATH_RECT ? gsk_clip_node_new(node, &rect.bounds) : gsk_rounded_clip_node_new(node, &rect);
		gsk_render_node_unref(node);
		return _INTPTR(clipped);
	}
	graphene_rect_t bounds;
	gsk_path_get_bounds(_PTR(path_ptr), &bounds);
	GskRenderNode *color = gsk_color_node_new(&(GdkRGBA){1, 1, 1, 1}, &bounds);
	GskPath *gtk_path = atl_path_for_gtk(_PTR(path_ptr), TRUE);
	GskRenderNode *mask = gsk_fill_node_new(color, gtk_path, fill_rule);
	gsk_path_unref(gtk_path);
	GskRenderNode *clipped_node = gsk_mask_node_new(node, mask, GSK_MASK_MODE_ALPHA);
	gsk_render_node_unref(mask);
	gsk_render_node_unref(color);
	gsk_render_node_unref(node);
	return _INTPTR(clipped_node);
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeOpacity(JNIEnv *env, jobject this, jlong node_ptr, jfloat alpha)
{
	GskRenderNode *node = _PTR(node_ptr);
	GskRenderNode *opacity_node = gsk_opacity_node_new(node, alpha);
	gsk_render_node_unref(node);
	return _INTPTR(opacity_node);
}

JNIEXPORT void JNICALL Java_android_view_RenderNode_nativeUnref(JNIEnv *env, jobject this, jlong node_ptr)
{
	if (node_ptr != 0)
		gsk_render_node_unref(_PTR(node_ptr));
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeAddStubNode(JNIEnv *env, jobject this, jlong snapshot_ptr)
{
	GtkSnapshot *snapshot = _PTR(snapshot_ptr);
	GdkRGBA rgba = {
		.red = 0.f,
		.green = 0.f,
		.blue = 0.f,
		.alpha = 0.f,
	};
	GskRenderNode *stub_node = gsk_color_node_new(&rgba, &GRAPHENE_RECT_INIT(0.0f, 0.0f, 0.0f, 0.0f));
	gtk_snapshot_append_node(snapshot, stub_node);
	gsk_render_node_unref(stub_node);
	return _INTPTR(stub_node);
}

JNIEXPORT jlong JNICALL Java_android_view_RenderNode_nativeCreateEmpyNode(JNIEnv *env, jobject this)
{
	return _INTPTR(gsk_container_node_new(NULL, 0));
}
