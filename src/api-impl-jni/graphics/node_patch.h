#ifndef NODE_PATCH_H
#define NODE_PATCH_H

#include <gsk/gsk.h>

/*
 * A recorded drawing (a Compose layer, a view's draw()) contains the nodes of its
 * children at the places where they were drawn. When only a child changed, the
 * recording is kept and the child's old node is replaced by its new one.
 */
struct atl_node_patch {
	GskRenderNode **old_nodes;
	GskRenderNode **new_nodes;
	gsize n_nodes;
	GHashTable *index; /* old node -> its position + 1; made by atl_node_patch_init for many nodes */
	guint8 *found;     /* optional, n_nodes entries: set to 1 for every old node that was met */
};

void atl_node_patch_init(struct atl_node_patch *patch);
void atl_node_patch_clear(struct atl_node_patch *patch);
/* returns a new reference: the node with every old node replaced by its new one */
GskRenderNode *atl_node_patch_apply(GskRenderNode *node, const struct atl_node_patch *patch);

#endif
