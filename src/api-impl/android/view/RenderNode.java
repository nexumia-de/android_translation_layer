package android.view;

import android.atl.GskCanvas;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class RenderNode {

	private long render_node = 0;
	private long transformed_node = 0;
	private List<RenderNode> children = new ArrayList<RenderNode>();
	private List<Long> children_nodes = new ArrayList<Long>();
	/*
	 * getGskNode() asked every node drawn into this one for its node, down the whole tree, in
	 * every frame: Compose draws its root content again for each frame of a TextureView in it,
	 * and every layer below it was visited (Duolingo's home screen: a quarter of each pass).
	 * A node now knows the nodes whose recordings draw it; a change marks it and them, and a
	 * node that is not marked returns the node it built last.
	 */
	private boolean node_changed = true;
	private List<WeakReference<RenderNode>> parents = new ArrayList<>();

	private int left = 0;
	private int top = 0;
	private float width = 0.0f;
	private float height = 0.0f;
	private float scaleX = 1.0f;
	private float scaleY = 1.0f;
	private float translationX = 0.0f;
	private float translationY = 0.0f;
	private float elevation = 0.0f;
	private float rotation = 0.0f;
	private float rotationX = 0.0f;
	private float rotationY = 0.0f;
	private float cameraDistance = 0.0f;
	private float pivotX = 0.0f;
	private float pivotY = 0.0f;
	private boolean clipToBounds = true;
	private boolean clipToOutline = false;
	private float alpha = 1.0f;
	private Outline outline = null;

	private native long nativeCreateSnapshot();
	private native long nativeCreateNode(long snapshot);
	private native long nativePatchNode(long node, long[] old_children, long[] new_children);
	private native long nativeTransform(long node, float scaleX, float scaleY, float translationX, float translationY, float rotation, float pivotX, float pivotY);
	private native long nativeClip(long node, float left, float top, float right, float bottom);
	private native long nativeClipRounded(long node, float left, float top, float right, float bottom, float radius);
	private native long nativeClipPath(long node, long path, int fill_rule);
	private native long nativeOpacity(long node, float alpha);
	private native void nativeUnref(long node);
	private native long nativeAddStubNode(long snapshot);
	private native long nativeCreateEmpyNode();

	public static RenderNode create(String name, View view) {
		return new RenderNode();
	}

	public float getScaleX() {
		return scaleX;
	}

	public boolean setScaleX(float scaleX) {
		boolean changed = this.scaleX != scaleX;
		if (changed)
			propertiesChanged();
		this.scaleX = scaleX;
		return changed;
	}

	public float getScaleY() {
		return scaleY;
	}

	public boolean setScaleY(float scaleY) {
		boolean changed = this.scaleY != scaleY;
		if (changed)
			propertiesChanged();
		this.scaleY = scaleY;
		return changed;
	}

	public float getTranslationX() {
		return translationX;
	}

	public boolean setTranslationX(float translationX) {
		boolean changed = this.translationX != translationX;
		if (changed)
			propertiesChanged();
		this.translationX = translationX;
		return changed;
	}

	public float getTranslationY() {
		return translationY;
	}

	public boolean setTranslationY(float translationY) {
		boolean changed = this.translationY != translationY;
		if (changed)
			propertiesChanged();
		this.translationY = translationY;
		return changed;
	}

	public float getElevation() {
		return elevation;
	}

	public boolean setElevation(float elevation) {
		boolean changed = this.elevation != elevation;
		this.elevation = elevation;
		return changed;
	}

	public float getRotation() {
		return rotation;
	}

	public boolean setRotation(float rotation) {
		boolean changed = this.rotation != rotation;
		if (changed)
			propertiesChanged();
		this.rotation = rotation;
		return changed;
	}

	public float getRotationX() {
		return rotationX;
	}

	public boolean setRotationX(float rotationX) {
		boolean changed = this.rotationX != rotationX;
		this.rotationX = rotationX;
		return changed;
	}

	public float getRotationY() {
		return rotationY;
	}

	public boolean setRotationY(float rotationY) {
		boolean changed = this.rotationY != rotationY;
		this.rotationY = rotationY;
		return changed;
	}

	public float getCameraDistance() {
		return cameraDistance;
	}

	public boolean setCameraDistance(float cameraDistance) {
		boolean changed = this.cameraDistance != cameraDistance;
		this.cameraDistance = cameraDistance;
		return changed;
	}

	public float getPivotX() {
		return pivotX;
	}

	public boolean setPivotX(float pivotX) {
		boolean changed = this.pivotX != pivotX;
		if (changed)
			propertiesChanged();
		this.pivotX = pivotX;
		return changed;
	}

	public float getPivotY() {
		return pivotY;
	}

	public boolean setPivotY(float pivotY) {
		boolean changed = this.pivotY != pivotY;
		if (changed)
			propertiesChanged();
		this.pivotY = pivotY;
		return changed;
	}

	public boolean getClipToOutline() {
		return clipToOutline;
	}

	public boolean setClipToOutline(boolean clipToOutline) {
		boolean changed = this.clipToOutline != clipToOutline;
		if (changed)
			propertiesChanged();
		this.clipToOutline = clipToOutline;
		return changed;
	}

	public boolean setClipToBounds(boolean clipToBounds) {
		boolean changed = this.clipToBounds != clipToBounds;
		if (changed)
			propertiesChanged();
		this.clipToBounds = clipToBounds;
		return changed;
	}

	public float getAlpha() {
		return alpha;
	}

	public boolean setAlpha(float alpha) {
		boolean changed = this.alpha != alpha;
		if (changed)
			propertiesChanged();
		this.alpha = alpha;
		return changed;
	}

	public int getLeft() {
		return left;
	}

	public int getTop() {
		return top;
	}

	public int getRight() {
		return left + (int)width;
	}

	public int getBottom() {
		return top + (int)height;
	}

	public int getWidth() {
		return (int)width;
	}

	public int getHeight() {
		return (int)height;
	}

	public boolean isValid() {
		return render_node != 0;
	}

	public boolean setLeftTopRightBottom(int left, int top, int right, int bottom) {
		boolean changed = this.left != left || this.top != top || width != right - left || height != bottom - top;
		if (changed)
			propertiesChanged();
		this.left = left;
		this.top = top;
		width = right - left;
		height = bottom - top;
		return changed;
	}

	public boolean offsetLeftAndRight(int offset) {
		return setLeftTopRightBottom(left + offset, top, left + offset + (int)width, top + (int)height);
	}

	public boolean offsetTopAndBottom(int offset) {
		return setLeftTopRightBottom(left, top + offset, left + (int)width, top + offset + (int)height);
	}

	/* the node has to be built again, and so have the nodes drawing it */
	private void markChanged() {
		if (node_changed)
			return; // so are the parents: they were built after this node was
		node_changed = true;
		for (int i = parents.size() - 1; i >= 0; i--) {
			RenderNode parent = parents.get(i).get();
			if (parent == null)
				parents.remove(i);
			else
				parent.markChanged();
		}
	}

	private void propertiesChanged() {
		nativeUnref(transformed_node);
		transformed_node = 0;
		markChanged();
	}

	private void addParent(RenderNode parent) {
		for (int i = 0; i < parents.size(); i++)
			if (parents.get(i).get() == parent)
				return;
		parents.add(new WeakReference<>(parent));
	}

	private void removeParent(RenderNode parent) {
		for (int i = parents.size() - 1; i >= 0; i--) {
			RenderNode p = parents.get(i).get();
			if (p == null || p == parent)
				parents.remove(i);
		}
	}

	private void clearChildren() {
		for (int i = 0; i < children.size(); i++)
			children.get(i).removeParent(this);
		children.clear();
		children_nodes.clear();
	}

	public void discardDisplayList() {
		nativeUnref(render_node);
		nativeUnref(transformed_node);
		render_node = 0;
		transformed_node = 0;
		clearChildren();
		markChanged();
	}

	public void destroyDisplayListData() {
		discardDisplayList();
	}

	public boolean setLayerType(int layerType) {
		return false;
	}

	public boolean hasOverlappingRendering() {
		return false;
	}

	public boolean setHasOverlappingRendering(boolean hasOverlappingRendering) {
		return false;
	}

	public boolean setLayerPaint(Paint paint) {
		return false;
	}

	public boolean setOutline(Outline outline) {
		/* Compose sets the same Outline object again after changing it */
		propertiesChanged();
		this.outline = outline;
		return true;
	}

	public long getGskNode() {
		if (!node_changed && transformed_node != 0)
			return transformed_node;
		if (render_node == 0)
			render_node = nativeCreateEmpyNode();
		long old_render_node = render_node;
		/* all changed children in one pass over the node: with one pass per child, a frame in
		 * which one view deep in a Compose tree changed walked the tree at every level above it.
		 * Only the changed ones are passed: the native side indexed every child for each pass */
		long[] old_nodes = null;
		long[] new_nodes = null;
		int n_changed = 0;
		for (int i = 0; i < children.size(); i++) {
			long new_child_node = children.get(i).getGskNode();
			long old_child_node = children_nodes.get(i);
			if (new_child_node == old_child_node)
				continue;
			if (old_nodes == null) {
				old_nodes = new long[children.size() - i];
				new_nodes = new long[children.size() - i];
			}
			old_nodes[n_changed] = old_child_node;
			new_nodes[n_changed] = new_child_node;
			n_changed++;
			children_nodes.set(i, new_child_node);
		}
		if (n_changed > 0) {
			if (n_changed < old_nodes.length) {
				old_nodes = Arrays.copyOf(old_nodes, n_changed);
				new_nodes = Arrays.copyOf(new_nodes, n_changed);
			}
			render_node = nativePatchNode(render_node, old_nodes, new_nodes);
		}
		if (transformed_node == 0 || old_render_node != render_node) {
			nativeUnref(transformed_node);
			// the outline is in the node's own coordinates, so clip before moving the node to its position
			long clipped_node = nativeTransform(render_node, 1.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f);
			if (clipToOutline && outline != null) {
				Rect bounds = new Rect();
				if (outline.mMode == Outline.MODE_PATH && outline.mPath != null) {
					// getRect() is empty for a path, which clipped everything (Compose's shapes with unequal corners)
					clipped_node = nativeClipPath(clipped_node, outline.mPath.getGskPath(), outline.mPath.getFillType().fill_rule);
				} else if (outline.getRect(bounds) && outline.getRadius() > 0) {
					clipped_node = nativeClipRounded(clipped_node, bounds.left, bounds.top, bounds.right, bounds.bottom, outline.getRadius());
				} else {
					outline.getRect(bounds);
					clipped_node = nativeClip(clipped_node, bounds.left, bounds.top, bounds.right, bounds.bottom);
				}
			} else if (clipToBounds) {
				clipped_node = nativeClip(clipped_node, 0, 0, width, height);
			}
			/* Compose hides content with graphicsLayer { alpha = 0f }, e.g. the collapsed variant of a header */
			if (alpha < 1.0f)
				clipped_node = nativeOpacity(clipped_node, Math.max(alpha, 0.0f));
			transformed_node = nativeTransform(clipped_node, scaleX, scaleY, left + translationX, top + translationY, rotation, pivotX, pivotY);
			nativeUnref(clipped_node);
		}
		node_changed = false;
		return transformed_node;
	}

	public DisplayListCanvas start(int width, int height) {
		this.width = width;
		this.height = height;
		clearChildren();
		return new GskCanvas(nativeCreateSnapshot()) {
			@Override
			public void drawRenderNode(RenderNode node) {
				/* gtk_snapshot_append_node() may unpack container nodes since GTK 4.22 https://gitlab.gnome.org/GNOME/gtk/-/merge_requests/9488
				 * We prevent this using stub nodes, because we need the container nodes as handles in nativePatchNode() */
				long stub_node = nativeAddStubNode(atlSnapshot());
				children.add(node);
				children_nodes.add(stub_node);
				node.addParent(RenderNode.this);
			}
		};
	}

	public void end(DisplayListCanvas canvas) {
		nativeUnref(render_node);
		render_node = nativeCreateNode(((GskCanvas)canvas).snapshot);
		((GskCanvas)canvas).snapshot = 0;
		propertiesChanged();
	}

	public void getMatrix(Matrix matrix) {
		matrix.reset();
		matrix.setTranslate(translationX, translationY);
		matrix.preRotate(rotation, pivotX, pivotY);
		matrix.preScale(scaleX, scaleY, pivotX, pivotY);
	}
}
