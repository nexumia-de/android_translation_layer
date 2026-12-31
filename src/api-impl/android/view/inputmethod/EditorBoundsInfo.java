package android.view.inputmethod;

import android.graphics.RectF;

/* API 33, for CursorAnchorInfo */
public final class EditorBoundsInfo {
	private final RectF editorBounds;
	private final RectF handwritingBounds;

	private EditorBoundsInfo(RectF editorBounds, RectF handwritingBounds) {
		this.editorBounds = editorBounds;
		this.handwritingBounds = handwritingBounds;
	}

	public RectF getEditorBounds() {
		return editorBounds;
	}

	public RectF getHandwritingBounds() {
		return handwritingBounds;
	}

	public static final class Builder {
		private RectF editorBounds;
		private RectF handwritingBounds;

		public Builder setEditorBounds(RectF bounds) {
			editorBounds = bounds;
			return this;
		}

		public Builder setHandwritingBounds(RectF bounds) {
			handwritingBounds = bounds;
			return this;
		}

		public EditorBoundsInfo build() {
			return new EditorBoundsInfo(editorBounds, handwritingBounds);
		}
	}
}
