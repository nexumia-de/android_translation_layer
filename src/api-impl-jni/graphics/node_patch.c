#include "node_patch.h"

void atl_node_patch_init(struct atl_node_patch *patch)
{
	patch->index = NULL;
	if (patch->n_nodes > 8) {
		patch->index = g_hash_table_new(NULL, NULL);
		/* backwards: a node drawn twice is found at its first position, as without the table */
		for (gsize i = patch->n_nodes; i > 0; i--)
			g_hash_table_insert(patch->index, patch->old_nodes[i - 1], GSIZE_TO_POINTER(i));
	}
}

void atl_node_patch_clear(struct atl_node_patch *patch)
{
	g_clear_pointer(&patch->index, g_hash_table_unref);
}

/* a node with one child: patch the child, and build the node again when it changed */
#define ONE_CHILD(get_child, new_node_expr) \
	{ \
		GskRenderNode *old_child = get_child(node); \
		GskRenderNode *child = atl_node_patch_apply(old_child, patch); \
		new_node = child != old_child ? (new_node_expr) : gsk_render_node_ref(node); \
		gsk_render_node_unref(child); \
		break; \
	}

#define TWO_CHILDREN(get_a, get_b, new_node_expr) \
	{ \
		GskRenderNode *old_a = get_a(node); \
		GskRenderNode *old_b = get_b(node); \
		GskRenderNode *a = atl_node_patch_apply(old_a, patch); \
		GskRenderNode *b = atl_node_patch_apply(old_b, patch); \
		new_node = a != old_a || b != old_b ? (new_node_expr) : gsk_render_node_ref(node); \
		gsk_render_node_unref(a); \
		gsk_render_node_unref(b); \
		break; \
	}

/*
 * The node of a child is never looked into, changed or not: a child is drawn at this
 * level only, and its subtree (with those of its own children) is most of the tree.
 * A node type that is not known here is kept as it is; a child below it is then not
 * marked as found, and the caller has to draw again.
 */
GskRenderNode *atl_node_patch_apply(GskRenderNode *node, const struct atl_node_patch *patch)
{
	if (patch->index) {
		gsize i = GPOINTER_TO_SIZE(g_hash_table_lookup(patch->index, node));
		if (i) {
			if (patch->found)
				patch->found[i - 1] = 1;
			return gsk_render_node_ref(patch->new_nodes[i - 1]);
		}
	} else {
		for (gsize i = 0; i < patch->n_nodes; i++) {
			if (patch->old_nodes[i] == node) {
				if (patch->found)
					patch->found[i] = 1;
				return gsk_render_node_ref(patch->new_nodes[i]);
			}
		}
	}
	GskRenderNode *new_node;
	switch (gsk_render_node_get_node_type(node)) {
		case GSK_CONTAINER_NODE: {
			guint n_children = gsk_container_node_get_n_children(node);
			GskRenderNode **children = g_new(GskRenderNode *, n_children);
			gboolean modified = FALSE;
			for (guint i = 0; i < n_children; i++) {
				children[i] = atl_node_patch_apply(gsk_container_node_get_child(node, i), patch);
				modified |= children[i] != gsk_container_node_get_child(node, i);
			}
			if (modified)
				new_node = gsk_container_node_new(children, n_children);
			else
				new_node = gsk_render_node_ref(node);
			for (guint i = 0; i < n_children; i++)
				gsk_render_node_unref(children[i]);
			g_free(children);
			break;
		}
		case GSK_TRANSFORM_NODE:
			ONE_CHILD(gsk_transform_node_get_child, gsk_transform_node_new(child, gsk_transform_node_get_transform(node)))
		case GSK_CLIP_NODE:
			ONE_CHILD(gsk_clip_node_get_child, gsk_clip_node_new(child, gsk_clip_node_get_clip(node)))
		case GSK_ROUNDED_CLIP_NODE:
			ONE_CHILD(gsk_rounded_clip_node_get_child, gsk_rounded_clip_node_new(child, gsk_rounded_clip_node_get_clip(node)))
		case GSK_OPACITY_NODE:
			ONE_CHILD(gsk_opacity_node_get_child, gsk_opacity_node_new(child, gsk_opacity_node_get_opacity(node)))
		case GSK_COLOR_MATRIX_NODE:
			ONE_CHILD(gsk_color_matrix_node_get_child, gsk_color_matrix_node_new(child, gsk_color_matrix_node_get_color_matrix(node), gsk_color_matrix_node_get_color_offset(node)))
		case GSK_BLUR_NODE:
			ONE_CHILD(gsk_blur_node_get_child, gsk_blur_node_new(child, gsk_blur_node_get_radius(node)))
		case GSK_DEBUG_NODE:
			ONE_CHILD(gsk_debug_node_get_child, gsk_debug_node_new(child, g_strdup(gsk_debug_node_get_message(node))))
		case GSK_FILL_NODE:
			ONE_CHILD(gsk_fill_node_get_child, gsk_fill_node_new(child, gsk_fill_node_get_path(node), gsk_fill_node_get_fill_rule(node)))
		case GSK_STROKE_NODE:
			ONE_CHILD(gsk_stroke_node_get_child, gsk_stroke_node_new(child, gsk_stroke_node_get_path(node), gsk_stroke_node_get_stroke(node)))
		case GSK_SHADOW_NODE: {
			GskRenderNode *old_child = gsk_shadow_node_get_child(node);
			GskRenderNode *child = atl_node_patch_apply(old_child, patch);
			if (child != old_child) {
				gsize n_shadows = gsk_shadow_node_get_n_shadows(node);
				GskShadow *shadows = g_new(GskShadow, n_shadows);
				for (gsize i = 0; i < n_shadows; i++)
					shadows[i] = *gsk_shadow_node_get_shadow(node, i);
				new_node = gsk_shadow_node_new(child, shadows, n_shadows);
				g_free(shadows);
			} else {
				new_node = gsk_render_node_ref(node);
			}
			gsk_render_node_unref(child);
			break;
		}
		case GSK_MASK_NODE:
			TWO_CHILDREN(gsk_mask_node_get_source, gsk_mask_node_get_mask, gsk_mask_node_new(a, b, gsk_mask_node_get_mask_mode(node)))
		case GSK_BLEND_NODE:
			TWO_CHILDREN(gsk_blend_node_get_bottom_child, gsk_blend_node_get_top_child, gsk_blend_node_new(a, b, gsk_blend_node_get_blend_mode(node)))
		case GSK_CROSS_FADE_NODE:
			TWO_CHILDREN(gsk_cross_fade_node_get_start_child, gsk_cross_fade_node_get_end_child, gsk_cross_fade_node_new(a, b, gsk_cross_fade_node_get_progress(node)))
		default:
			new_node = gsk_render_node_ref(node);
	}
	return new_node;
}
