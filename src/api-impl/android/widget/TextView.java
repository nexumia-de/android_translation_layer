package android.widget;

import android.annotation.UnsupportedAppUsage;
import android.atl.annotation.Export;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.LocaleList;
import android.text.BoringLayout;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.TextDirectionHeuristic;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.BaseMovementMethod;
import android.text.method.KeyListener;
import android.text.method.MovementMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.method.TransformationMethod;
import android.text.Spanned;
import android.text.style.CharacterStyle;
import android.text.style.DynamicDrawableSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.URLSpan;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.ArrayList;

public class TextView extends View {
	private int inputType;
	private KeyListener keyListener;
	private boolean singleLine;
	private TransformationMethod transformationMethod;

	private ColorStateList colors = new ColorStateList(new int[][] {new int[0]}, new int[1]);
	private CharSequence text = "";
	private TextPaint paint = new TextPaint();
	private boolean include_padding = false;
	private int break_strategy = 0 /*BREAK_STRATEGY_SIMPLE*/;
	private int hyphenation_frequency = 0 /*HYPHENATION_FREQUENCY_NONE*/;
	/* as on Android, and as the label starts out; React Native's ReactTextView sets a
	 * centred textAlign only when the gravity it reads differs, so CENTER here left
	 * centred texts at the left (Discord) */
	private int gravity = Gravity.TOP | Gravity.START;
	private int maxLines = -1;
	private CharSequence hint;
	private Typeface typeface;
	private ColorStateList hintColors;
	private OnEditorActionListener onEditorActionListener;
	private ArrayList<TextWatcher> textChangeListeners;

	public TextView(Context context, AttributeSet attrs) {
		this(context, attrs, 0);
	}

	public TextView(Context context) {
		this(context, null);
	}

	public TextView(Context context, AttributeSet attrs, int defStyleAttr) {
		this(context, attrs, defStyleAttr, 0);
	}

	public TextView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
		super(context, attrs, defStyleAttr, defStyleRes);

		TypedArray a = context.obtainStyledAttributes(attrs, com.android.internal.R.styleable.TextView, defStyleAttr, 0);
		try {
			if (a.hasValue(com.android.internal.R.styleable.TextView_text)) {
				setText(a.getText(com.android.internal.R.styleable.TextView_text));
			}

			int ap = a.getResourceId(com.android.internal.R.styleable.TextView_textAppearance, -1);
			if (ap != -1)
				setTextAppearance(ap);
			if (a.hasValue(com.android.internal.R.styleable.TextView_fontFamily)) {
				Typeface font = getFontFamily(a, com.android.internal.R.styleable.TextView_fontFamily);
				if (font != null)
					setTypeface(font, getTypefaceStyle());
			}
			if (a.hasValue(com.android.internal.R.styleable.TextView_textColor)) {
				setTextColor(a.getColorStateList(com.android.internal.R.styleable.TextView_textColor));
			}
			if (a.hasValue(com.android.internal.R.styleable.TextView_textSize)) {
				setRawTextSize(a.getDimensionPixelSize(com.android.internal.R.styleable.TextView_textSize, 10));
			}

			Drawable left = a.getDrawable(com.android.internal.R.styleable.TextView_drawableLeft);
			Drawable top = a.getDrawable(com.android.internal.R.styleable.TextView_drawableTop);
			Drawable right = a.getDrawable(com.android.internal.R.styleable.TextView_drawableRight);
			Drawable bottom = a.getDrawable(com.android.internal.R.styleable.TextView_drawableBottom);
			if (a.hasValue(com.android.internal.R.styleable.TextView_drawableStart))
				left = a.getDrawable(com.android.internal.R.styleable.TextView_drawableStart);
			if (a.hasValue(com.android.internal.R.styleable.TextView_drawableEnd))
				right = a.getDrawable(com.android.internal.R.styleable.TextView_drawableEnd);
			if (left != null || top != null || right != null || bottom != null)
				setCompoundDrawablesWithIntrinsicBounds(left, top, right, bottom);
			setCompoundDrawablePadding(a.getDimensionPixelSize(com.android.internal.R.styleable.TextView_drawablePadding, 0));

			if (a.getBoolean(com.android.internal.R.styleable.TextView_singleLine, false))
				setSingleLine();
			else if (a.hasValue(com.android.internal.R.styleable.TextView_maxLines))
				setMaxLines(a.getInt(com.android.internal.R.styleable.TextView_maxLines, -1));
			else if (a.hasValue(com.android.internal.R.styleable.TextView_lines))
				setLines(a.getInt(com.android.internal.R.styleable.TextView_lines, -1));

			if (a.hasValue(com.android.internal.R.styleable.TextView_ems)) {
				setEms(a.getInt(com.android.internal.R.styleable.TextView_ems, -1));
			} else {
				if (a.hasValue(com.android.internal.R.styleable.TextView_minEms))
					setMinEms(a.getInt(com.android.internal.R.styleable.TextView_minEms, -1));
				if (a.hasValue(com.android.internal.R.styleable.TextView_maxEms))
					setMaxEms(a.getInt(com.android.internal.R.styleable.TextView_maxEms, -1));
			}

			if (a.hasValue(com.android.internal.R.styleable.TextView_gravity)) {
				setGravity(a.getInt(com.android.internal.R.styleable.TextView_gravity, gravity));
			}

			if (a.hasValue(com.android.internal.R.styleable.TextView_textStyle)) {
				int textStyle = a.getInt(com.android.internal.R.styleable.TextView_textStyle, 0);
				setTypeface(getTypeface(), textStyle);
			}

			hintColors = a.getColorStateList(com.android.internal.R.styleable.TextView_textColorHint);
			if (a.hasValue(com.android.internal.R.styleable.TextView_hint)) {
				setHint(a.getText(com.android.internal.R.styleable.TextView_hint));
			}

			if (a.hasValue(com.android.internal.R.styleable.TextView_textAllCaps)) {
				boolean allCaps = a.getBoolean(com.android.internal.R.styleable.TextView_textAllCaps, false);
				setAllCaps(allCaps);
			}

			if (a.hasValue(com.android.internal.R.styleable.TextView_inputType))
				setInputType(a.getInt(com.android.internal.R.styleable.TextView_inputType, 0));
			else if (a.getBoolean(com.android.internal.R.styleable.TextView_password, false))
				setTransformationMethod(PasswordTransformationMethod.getInstance());
		} catch (java.lang.Exception e) {
			System.out.println("exception while inflating TextView:");
			e.printStackTrace();
		}

		a.recycle();
		haveCustomMeasure = false;
		constructed = true;
		/* the text alignment View's constructor read could not be applied yet */
		if (getTextAlignment() != TEXT_ALIGNMENT_GRAVITY)
			native_setGravity(widget, getEffectiveGravity());
	}

	@Override
	protected native long native_constructor(Context context, AttributeSet attrs);

	public void setText(int resId) {
		setText(getContext().getResources().getText(resId));
	}

	public void setText(CharSequence text) {
		setText(text, BufferType.NORMAL);
	}

	public void setText(CharSequence text, BufferType type) {
		this.text = text == null ? "" : text;
		/* apps add spans later to a text they set as spannable */
		if (type == BufferType.SPANNABLE && !(this.text instanceof android.text.Spannable))
			this.text = new android.text.SpannableString(this.text);
		leadingMargin = getLeadingMargin();
		leadingMarginPrefix = makeLeadingMarginPrefix(leadingMargin);
		syncTextSizeWithPaint();
		native_setText(text != null ? leadingMarginPrefix + text : null);
		cutText = null;
		showHintIfEmpty();
		applySpanStyles();
		/* the label shows the plain text: Html.fromHtml parses the markup, and a Spanned's
		 * text (URLs with '&', a literal '<') is no Pango markup */
		requestLayout();
	}

	/* GtkLabel has no indent for the first line (LeadingMarginSpan, e.g. to leave room for
	 * an icon the app puts there): the label gets that many no-break spaces before the text */
	private int leadingMargin = 0;
	private String leadingMarginPrefix = "";

	private int getLeadingMargin() {
		if (!(text instanceof android.text.Spanned) || text.length() == 0)
			return 0;
		int margin = 0;
		for (LeadingMarginSpan span : ((android.text.Spanned)text).getSpans(0, 0, LeadingMarginSpan.class))
			margin += span.getLeadingMargin(true);
		return margin;
	}

	private String makeLeadingMarginPrefix(int margin) {
		if (margin <= 0)
			return "";
		StringBuilder prefix = new StringBuilder();
		float remaining = margin;
		for (String space : new String[] {"\u00a0", "\u202f"}) {
			float width = Layout.getDesiredWidth(space, paint);
			for (; width > 0 && remaining >= width && prefix.length() < 100; remaining -= width)
				prefix.append(space);
		}
		return prefix.toString();
	}

	@Override
	protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
		syncTextSizeWithPaint();
		/* a LeadingMarginSpan added to the text after setText, followed by requestLayout */
		int margin = getLeadingMargin();
		if (margin != leadingMargin && text.length() != 0) {
			leadingMargin = margin;
			leadingMarginPrefix = makeLeadingMarginPrefix(margin);
			native_setText(leadingMarginPrefix + text);
			cutText = null;
			applySpanStyles();
		}
		cutToMaxLines(widthMeasureSpec);
		super.onMeasure(widthMeasureSpec, heightMeasureSpec);
		/* as on Android: a width in ems (one em is the line height) unless the width is given */
		int mode = MeasureSpec.getMode(widthMeasureSpec);
		if ((minEms > 0 || maxEms > 0) && mode != MeasureSpec.EXACTLY) {
			int em = getLineHeight();
			int padding = getCompoundPaddingLeft() + getCompoundPaddingRight() + getPaddingLeft() + getPaddingRight();
			int width = getMeasuredWidth();
			if (maxEms > 0)
				width = Math.min(width, maxEms * em + padding);
			if (minEms > 0)
				width = Math.max(width, minEms * em + padding);
			if (mode == MeasureSpec.AT_MOST)
				width = Math.min(width, MeasureSpec.getSize(widthMeasureSpec));
			if (width != getMeasuredWidth())
				setMeasuredDimension(width, getMeasuredHeight());
		}
	}

	/* the text the label shows when cutToMaxLines shortened it, else null */
	private String cutText;

	/* GtkLabel (Pango) limits the lines of each paragraph, not of the whole text: a text
	 * with line breaks showed all its paragraphs. With maxLines, the label gets the text
	 * up to the end of the last allowed line and an ellipsis. mydealz collapses a deal's
	 * description to 9 lines and puts its "Show more" row under it. */
	private void cutToMaxLines(int widthMeasureSpec) {
		int width = MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight();
		String full = leadingMarginPrefix + text;
		String shown = full;
		/* Button and EditText have no label of their own (see native_setMaxLines) */
		if (maxLines > 0 && width > 0 && !(this instanceof EditText) && !(this instanceof Button)
		    && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED
		    && TextUtils.indexOf(text, '\n') >= 0) {
			Layout layout = new BoringLayout(full, getPaint(), width, Layout.Alignment.ALIGN_NORMAL, 1, 0, new BoringLayout.Metrics(), false);
			if (layout.getLineCount() > maxLines) {
				/* Pango counts characters, Java UTF-16 units */
				int codePoints = Math.min(layout.getLineEnd(maxLines - 1), full.codePointCount(0, full.length()));
				int end = full.offsetByCodePoints(0, codePoints);
				while (end > 0 && Character.isWhitespace(full.charAt(end - 1)))
					end--;
				shown = full.substring(0, end) + "\u2026";
			}
		}
		if (shown != full) {
			if (!shown.equals(cutText)) {
				native_setText(shown);
				cutText = shown;
				applySpanStyles();
			}
		} else if (cutText != null) {
			native_setText(full);
			cutText = null;
			applySpanStyles();
		}
	}

	public void setText(char[] text, int start, int len) {
		setText(new String(text, start, len));
	}

	public final void append(CharSequence text) {
		append(text, 0, text.length());
	}

	public void append(CharSequence text, int start, int end) {
		setText(SpannableStringBuilder.valueOf(this.text).append(text, start, end));
	}

	private native final void native_set_markup(int bool);

	public native final void native_setText(String text);

	/* Colours, sizes, fonts, underlines and backgrounds of the text's spans become
	 * attributes of the label, taken from what each span does to a copy of the paint
	 * (as Layout does). Apps that put a text's whole style into spans, such as
	 * Discord's React Native text views, showed small black text before. */
	private boolean spanStyled;

	private void applySpanStyles() {
		boolean styled = text instanceof Spanned && text.length() != 0
		                 && ((Spanned)text).getSpans(0, text.length(), CharacterStyle.class).length != 0;
		if (!styled) {
			if (spanStyled)
				native_setSpanStyles(widget, null, 0);
			spanStyled = false;
			return;
		}
		Layout layout = new BoringLayout(text, paint, -1, Layout.Alignment.ALIGN_NORMAL, 1, 0, new BoringLayout.Metrics(), false);
		/* the label's text starts with the no-break spaces of a LeadingMarginSpan */
		native_setSpanStyles(widget, layout, leadingMarginPrefix.getBytes(StandardCharsets.UTF_8).length);
		spanStyled = true;
		addImageSpans();
	}

	/* GtkLabel draws no ReplacementSpan: the drawable of an ImageSpan is drawn in place of its
	 * text by a Pango shape renderer, where Android's DynamicDrawableSpan.draw puts it
	 * (relative to the baseline). DB Navigator ends station names with a chevron ImageSpan. */
	private void addImageSpans() {
		Spanned spanned = (Spanned)text;
		DynamicDrawableSpan[] spans = spanned.getSpans(0, spanned.length(), DynamicDrawableSpan.class);
		if (spans.length == 0)
			return;
		Paint.FontMetricsInt fm = paint.getFontMetricsInt();
		String shown = cutText != null ? cutText : leadingMarginPrefix + text;
		for (DynamicDrawableSpan span : spans) {
			int start = spanned.getSpanStart(span) + leadingMarginPrefix.length();
			int end = spanned.getSpanEnd(span) + leadingMarginPrefix.length();
			Drawable drawable = span.getDrawable();
			if (drawable == null || start < 0 || end <= start || end > shown.length())
				continue;
			Rect bounds = drawable.getBounds();
			if (bounds.isEmpty())
				continue;
			int top; // of the drawable's bounds, relative to the baseline
			switch (span.getVerticalAlignment()) {
				case DynamicDrawableSpan.ALIGN_BASELINE:
					top = -bounds.bottom;
					break;
				case DynamicDrawableSpan.ALIGN_CENTER:
					top = (fm.ascent + fm.descent) / 2 - bounds.height() / 2;
					break;
				default: // ALIGN_BOTTOM
					top = fm.descent - bounds.bottom;
			}
			int startByte = shown.substring(0, start).getBytes(StandardCharsets.UTF_8).length;
			int endByte = startByte + shown.substring(start, end).getBytes(StandardCharsets.UTF_8).length;
			native_addImageSpan(widget, drawable, startByte, endByte, bounds.right, bounds.bottom,
			                    bounds.left, top + bounds.top);
		}
	}
	private native void native_addImageSpan(long widget, Drawable drawable, int startByte, int endByte, int width, int ascent, int x, int y);
	private native void native_setSpanStyles(long widget, Layout layout, int offset);

	public void setTextSize(int unit, float size) {
		setRawTextSize(TypedValue.applyDimension(unit, size, getResources().getDisplayMetrics()));
	}

	/* scaled pixels (sp), as on Android; ATL took pixels, which differ from sp at a density
	 * above 1 (docs/hidpi.md) */
	public void setTextSize(float size) {
		setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
	}

	/* the text size in pixels: the paint, the widget, and a new layout, as Android's
	 * setRawTextSize does (it requests a layout and redraws) */
	void setRawTextSize(float size) {
		/* the paint is what getLayout() measures with */
		paint.setTextSize(size);
		widgetTextSize = size;
		applyTextSize(size);
		requestLayout();
		invalidate();
	}

	/* the size the widget shows; the paint can change without it: Android's TextView draws
	 * with getPaint(), and AppCompatTextView below API 27 sets a size as getPaint().setTextSize()
	 * plus requestLayout() (its auto-size helper). React Native's Text views do that through
	 * setTextSize(COMPLEX_UNIT_PX, ...), so ATL's label kept the theme's 14sp while the text was
	 * measured at its own size, and Doctolib's tab labels were cut ("Ho..."). */
	private float widgetTextSize = -1;

	private void syncTextSizeWithPaint() {
		if (paint != null && paint.getTextSize() != widgetTextSize) {
			widgetTextSize = paint.getTextSize();
			applyTextSize(widgetTextSize);
		}
	}

	/* the widget's side of setRawTextSize; Button, EditText and the GTK-drawn buttons have their own */
	void applyTextSize(float size) {
		native_setTextSize(size);
		/* the label's size replaced the sizes of the spans */
		if (spanStyled)
			applySpanStyles();
	}
	private native void native_setTextSize(float size);

	@Override
	public void requestLayout() {
		syncTextSizeWithPaint();
		super.requestLayout();
	}

	private native final void native_setTextColor(int color);
	private int current_text_color;
	private boolean has_text_color;
	private int native_text_color;
	private void applyTextColor(int color) {
		current_text_color = color;
		has_text_color = true;
		/* GTK draws the text after draw() with the colour last set: a colour that onDraw sets and
		 * sets back, e.g. for outlined text, would end up as the text colour */
		if (!atlIsInDraw())
			setNativeTextColor(color);
	}
	private void setNativeTextColor(int color) {
		native_text_color = color;
		native_setTextColor(color);
	}

	@Override
	protected void atlAfterDraw() {
		if (has_text_color && current_text_color != native_text_color)
			setNativeTextColor(current_text_color);
	}
	public void setTextColor(int color) {
		/* like Android, a later state change keeps this colour */
		colors = ColorStateList.valueOf(color);
		applyTextColor(color);
	}
	public void setTextColor(ColorStateList colors) {
		if (colors != null) {
			this.colors = colors;
			updateTextColor();
		}
	}
	@Override
	protected void drawableStateChanged() {
		super.drawableStateChanged();
		if (colors != null && colors.isStateful())
			updateTextColor();

		final int[] state = getDrawableState();
		for (Drawable dr : new Drawable[] {drawableLeft, drawableTop, drawableRight, drawableBottom}) {
			if (dr != null && dr.isStateful() && dr.setState(state)) {
				invalidateDrawable(dr);
			}
		}
	}

	private void updateTextColor() {
		applyTextColor(colors.getColorForState(getDrawableState(), colors.getDefaultColor()));
		showHintIfEmpty();
	}
	@Override
	public void setEnabled(boolean enabled) {
		super.setEnabled(enabled);
		if (colors != null)
			updateTextColor();
	}
	public void setTypeface(Typeface tf, int style) {
		setTypeface(style > 0 ? Typeface.create(tf, style) : tf);
	}

	/* the family comes from fontconfig, bold and italic from CSS */
	public void setTypeface(Typeface tf) {
		typeface = tf;
		paint.setTypeface(tf);
		native_setFontFamily(widget, tf != null ? tf.getFamily() : null);
		String[] classesToRemove = {"ATL-font-bold", "ATL-font-italic"};
		native_removeClasses(widget, classesToRemove);
		if (tf != null && tf.isBold())
			native_addClass(widget, "ATL-font-bold");
		if (tf != null && tf.isItalic())
			native_addClass(widget, "ATL-font-italic");
		/* another font measures differently, as on Android */
		requestLayout();
		invalidate();
	}

	private int getTypefaceStyle() {
		return typeface != null ? typeface.getStyle() : Typeface.NORMAL;
	}
	private native void native_setFontFamily(long widget, String family);
	public void setLineSpacing(float add, float mult) {}
	public final void setLinksClickable(boolean whether) {}

	public void setInputType(int type) {
		inputType = type;
		/* AOSP: only multi-line text stays multi-line (applySingleLine); ATL keeps
		 * the flag for the input type and leaves the line count alone */
		singleLine = (type & (InputType.TYPE_MASK_CLASS | InputType.TYPE_TEXT_FLAG_MULTI_LINE)) != (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
		int klass = type & 0xf; // InputType.TYPE_MASK_CLASS
		int variation = type & 0xff0; // InputType.TYPE_MASK_VARIATION
		boolean password = (klass == 1 && (variation == 0x80 || variation == 0xe0)) // text: password, web password
		                   || (klass == 2 && variation == 0x10); // number: password
		if (password)
			setTransformationMethod(PasswordTransformationMethod.getInstance());
		else if (transformationMethod instanceof PasswordTransformationMethod)
			setTransformationMethod(null);
	}

	private InputFilter[] filters = new InputFilter[0];

	public void setFilters(InputFilter[] filters) {
		if (filters == null)
			throw new IllegalArgumentException();
		this.filters = filters;
	}

	/* AOSP's setText: every filter sees the new text as an insertion into an empty text */
	final CharSequence filterNewText(CharSequence text) {
		Spanned empty = new SpannableStringBuilder("");
		for (InputFilter filter : filters) {
			CharSequence out = filter.filter(text, 0, text.length(), empty, 0, 0);
			if (out != null)
				text = out;
		}
		return text;
	}

	/* Typed or pasted text before the widget takes it: what the filters make of it, null when
	 * they leave it alone (or while setText replaces the text, which was filtered already).
	 * QUIRK: deletions are not shown to the filters; on Android a filter can refuse them. */
	@Export
	final String filterTyped(String dest, String source, int dstart, int dend) {
		if (replacingText || filters.length == 0)
			return null;
		Spanned current = new SpannableStringBuilder(dest);
		CharSequence text = source;
		boolean changed = false;
		for (InputFilter filter : filters) {
			CharSequence out = filter.filter(text, 0, text.length(), current, dstart, dend);
			if (out != null) {
				text = out;
				changed = true;
			}
		}
		return changed ? text.toString() : null;
	}
	public void setCursorVisible(boolean visible) {}
	public void setImeOptions(int imeOptions) {}

	public final ColorStateList getTextColors() { return colors; }
	public static ColorStateList getTextColors(Context context, TypedArray attrs) { return new ColorStateList(new int[][] {new int[0]}, new int[1]); }

	public TextPaint getPaint() {
		return paint;
	}

	public void addTextChangedListener(TextWatcher watcher) {
		if (textChangeListeners == null)
			textChangeListeners = new ArrayList<>();
		textChangeListeners.add(watcher);
	}

	public void removeTextChangedListener(TextWatcher watcher) {
		if (textChangeListeners != null)
			textChangeListeners.remove(watcher);
	}

	public void setOnEditorActionListener(TextView.OnEditorActionListener l) {
		onEditorActionListener = l;
	}

	/**
	 * Called when the text changed, after the TextWatchers' onTextChanged
	 * and before their afterTextChanged; does nothing by default.
	 */
	protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {}

	/* the text the TextWatchers saw last */
	private String watchedText = "";
	/* set while setText replaces the widget's text; its changes are reported once after */
	boolean replacingText;

	/* The widget's text changed (typing or setText). Like Android, report the
	 * changed range: beforeTextChanged with the old text, then onTextChanged,
	 * the onTextChanged hook and afterTextChanged with the new one. React
	 * Native keeps the old text from beforeTextChanged and fails without it. */
	@Export
	final void onWidgetTextChanged(CharSequence text) {
		if (!replacingText)
			dispatchTextChanged(text, false);
	}

	/* setText: Android reports the whole text as replaced, even by the same text */
	final void dispatchTextReplaced(CharSequence text) {
		dispatchTextChanged(text, true);
	}

	private void dispatchTextChanged(CharSequence text, boolean replaced) {
		String old = watchedText;
		String now = text.toString();
		if (old.equals(now) && !replaced)
			return;
		int start = 0;
		int oldEnd = old.length();
		int newEnd = now.length();
		if (!replaced) { // typing: the range between common prefix and suffix
			int max = Math.min(old.length(), now.length());
			while (start < max && old.charAt(start) == now.charAt(start))
				start++;
			while (oldEnd > start && newEnd > start && old.charAt(oldEnd - 1) == now.charAt(newEnd - 1)) {
				oldEnd--;
				newEnd--;
			}
		}
		int lengthBefore = oldEnd - start;
		int lengthAfter = newEnd - start;
		watchedText = now;

		ArrayList<TextWatcher> watchers = textChangeListeners != null ? new ArrayList<>(textChangeListeners) : null;
		if (watchers != null) {
			for (TextWatcher watcher : watchers)
				watcher.beforeTextChanged(old, start, lengthBefore, lengthAfter);
			for (TextWatcher watcher : watchers)
				watcher.onTextChanged(text, start, lengthBefore, lengthAfter);
		}
		onTextChanged(text, start, lengthBefore, lengthAfter);
		if (watchers != null) {
			for (TextWatcher watcher : watchers)
				watcher.afterTextChanged((Editable)text);
		}
	}

	@Export
	public void onEditorAction(int actionCode) {
		if (onEditorActionListener != null) {
			KeyEvent keyEvent = new KeyEvent(3 /* IME_ACTION_SEARCH */, KeyEvent.KEYCODE_ENTER);
			onEditorActionListener.onEditorAction(this, actionCode, keyEvent);
		}
	}

	public TransformationMethod getTransformationMethod() {
		return transformationMethod;
	}

	public void setHintTextColor(ColorStateList colorStateList) {
		hintColors = colorStateList;
		showHintIfEmpty();
	}
	public void setHintTextColor(int i) {
		setHintTextColor(ColorStateList.valueOf(i));
	}
	public void setLinkTextColor(ColorStateList colorStateList) {}

	public void setSelection(int i) {}
	public void setSelection(int i, int j) {}

	public int getSelectionStart() {
		return 0;
	}

	public int getSelectionEnd() {
		return 0;
	}

	public void setEllipsize(TextUtils.TruncateAt truncateAt) {}

	public void setTextAppearance(Context context, int appearance) {
		setTextAppearance(appearance);
	}


	public void setMinWidth(int minWidth) {
		setMinimumWidth(minWidth);
	}
	public void setMaxWidth(int maxWidth) {}

	public Typeface getTypeface() { return typeface; }

	public float getTextSize() {
		return paint.getTextSize();
	}

	public void setGravity(int gravity) {
		this.gravity = gravity;
		native_setGravity(widget, getEffectiveGravity());
	}

	/* the label is aligned by the text alignment where it is not GRAVITY (e.g. a
	 * button with gravity center_vertical and textAlignment center) */
	@Override
	public void setTextAlignment(int textAlignment) {
		super.setTextAlignment(textAlignment);
		if (constructed)
			native_setGravity(widget, getEffectiveGravity());
	}

	/* false while View's constructor runs: the fields of TextView are not set yet */
	private boolean constructed;

	private int getEffectiveGravity() {
		int horizontal;
		switch (getTextAlignment()) {
			case TEXT_ALIGNMENT_CENTER:
				horizontal = Gravity.CENTER_HORIZONTAL;
				break;
			case TEXT_ALIGNMENT_TEXT_START:
			case TEXT_ALIGNMENT_VIEW_START:
				horizontal = Gravity.LEFT;
				break;
			case TEXT_ALIGNMENT_TEXT_END:
			case TEXT_ALIGNMENT_VIEW_END:
				horizontal = Gravity.RIGHT;
				break;
			default:
				return gravity;
		}
		return (gravity & ~Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) | horizontal;
	}

	private native void native_setGravity(long widget, int gravity);

	public void setMaxLines(int maxLines) {
		this.maxLines = maxLines;
		native_setMaxLines(widget, maxLines);
		requestLayout();
	}

	public int getMaxLines() {
		return maxLines;
	}

	public boolean isSingleLine() {
		return maxLines == 1;
	}

	public ColorStateList getLinkTextColors() {
		return null;
	}

	public void setSingleLine() {
		setSingleLine(true);
	}

	public void setSingleLine(boolean singleLine) {
		this.singleLine = singleLine;
		setInputTypeSingleLine(singleLine);
		setMaxLines(singleLine ? 1 : -1);
	}

	/* AOSP: single line text drops TYPE_TEXT_FLAG_MULTI_LINE, other text gets it */
	void setInputTypeSingleLine(boolean singleLine) {
		if ((inputType & InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT)
			return;
		int type = singleLine ? inputType & ~InputType.TYPE_TEXT_FLAG_MULTI_LINE : inputType | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
		if (type != inputType) {
			inputType = type;
			onInputTypeChanged();
		}
	}

	boolean isSingleLineFlag() {
		return singleLine;
	}

	private native void native_setMaxLines(long widget, int maxLines);

	public int getGravity() {
		return gravity;
	}

	public int getCompoundPaddingTop() { return 0; }
	public int getCompoundPaddingBottom() { return 0; }

	public CharSequence getText() {
		return text;
	};

	private int compound_drawable_padding;

	/* the space between the text and its drawables */
	public void setCompoundDrawablePadding(int pad) {
		compound_drawable_padding = pad;
		native_setCompoundDrawablePadding(widget, pad);
		requestLayout();
	}
	private native void native_setCompoundDrawablePadding(long widget, int pad);

	protected native void native_setCompoundDrawables(long widget, Drawable left, Drawable top, Drawable right, Drawable bottom);

	// just to prevent garbage collection while native side uses it
	private Drawable drawableLeft = null;
	private Drawable drawableTop = null;
	private Drawable drawableRight = null;
	private Drawable drawableBottom = null;

	public void setCompoundDrawables(Drawable left, Drawable top, Drawable right, Drawable bottom) {
		native_setCompoundDrawables(widget, left, top, right, bottom);
		rememberCompoundDrawables(left, top, right, bottom);
	}

	void rememberCompoundDrawables(Drawable left, Drawable top, Drawable right, Drawable bottom) {
		drawableLeft = left;
		drawableTop = top;
		drawableRight = right;
		drawableBottom = bottom;
	}

	public void setAllCaps(boolean allCaps) {
		String[] classesToRemove = {"ATL-text-uppercase"};
		native_removeClasses(widget, classesToRemove);

		if (allCaps) {
			native_addClass(widget, "ATL-text-uppercase");
		}
	}

	public void setSaveEnabled(boolean enabled) {}

	public final void setAutoLinkMask(int mask) {}

	public void setEditableFactory(Editable.Factory factory) {}

	public KeyListener getKeyListener() { return keyListener; }

	public int getInputType() { return inputType; }

	public final void setTransformationMethod(TransformationMethod method) {
		transformationMethod = method;
		onTransformationMethodChanged();
	}

	/* for EditText, whose text is held by a GTK widget */
	void onTransformationMethodChanged() {}

	public InputFilter[] getFilters() { return filters; }


	public void setCompoundDrawablesRelative(Drawable start, Drawable top, Drawable end, Drawable bottom) {
		setCompoundDrawables(start, top, end, bottom);
	}

	public int getLineCount() { return 1; }

	public URLSpan[] getUrls() { return new URLSpan[0]; }

	public void setMovementMethod(MovementMethod method) {}

	public void setTextIsSelectable(boolean selectable) {}

	public MovementMethod getMovementMethod() {
		return new BaseMovementMethod();
	}

	public CharSequence getHint() { return hint; }

	public int getMinHeight() { return 0; }
	public int getMinWidth() { return 0; }
	public void setMinHeight(int minHeight) {
		setMinimumHeight(minHeight);
	}
	public void setMaxHeight(int maxHeight) {}

	public void setHorizontallyScrolling(boolean whether) {}
	public boolean getHorizontallyScrolling() {
		return false;
	}

	public static interface OnEditorActionListener {
		@Export
		public abstract boolean onEditorAction(TextView v, int actionId, KeyEvent event);
	}

	public static enum BufferType {
		EDITABLE,
		NORMAL,
		SPANNABLE,
	}

	/* As on Android, the layout of the last measure pass: apps read its lines in their
	 * onMeasure (to shrink the view to its longest line), before the view has a width. */
	public Layout getLayout() {
		int width = getMeasuredWidth() != 0 ? getMeasuredWidth() : getWidth();
		width = Math.max(width - getPaddingLeft() - getPaddingRight(), 0);
		/* with the text's spans, which change the size of its lines */
		CharSequence shown = leadingMarginPrefix.isEmpty() ? getText() : leadingMarginPrefix + getText();
		return new BoringLayout(shown, getPaint(), width, Layout.Alignment.ALIGN_NORMAL, 1, 0, new BoringLayout.Metrics(), false);
	}

	/* As on Android: top padding plus the first line's baseline. View's default (-1) made
	 * LinearLayout.getBaseline throw for a baseline-aligned TextView (mydealz deal cards). */
	@Override
	public int getBaseline() {
		Layout layout = getLayout();
		if (layout.getLineCount() == 0)
			return getPaddingTop() - getPaint().getFontMetricsInt().ascent;
		return getPaddingTop() + layout.getLineBaseline(0);
	}

	/* the colour last set; before any, the theme's primary text colour */
	public int getCurrentTextColor() {
		if (has_text_color)
			return current_text_color;
		TypedArray a = getContext().obtainStyledAttributes(new int[] {android.R.attr.textColorPrimary});
		ColorStateList primary = a.getColorStateList(0);
		a.recycle();
		return primary != null ? primary.getColorForState(getDrawableState(), primary.getDefaultColor()) : Color.BLACK;
	}


	public int getCompoundPaddingLeft() { return 0; }

	public int getCompoundPaddingRight() { return 0; }

	public void setHint(int resId) {
		setHint(getContext().getResources().getText(resId));
	}

	public float getLetterSpacing() { return 0.f; }

	public void setCompoundDrawablesRelativeWithIntrinsicBounds(int start, int top, int end, int bottom) {
		setCompoundDrawablesWithIntrinsicBounds(start, top, end, bottom);
	}

	public void setCompoundDrawablesRelativeWithIntrinsicBounds(Drawable start, Drawable top, Drawable end, Drawable bottom) {
		setCompoundDrawablesWithIntrinsicBounds(start, top, end, bottom);
	}

	public boolean getLinksClickable() { return true; }

	public boolean isTextSelectable() { return true; }

	public void setCompoundDrawablesWithIntrinsicBounds(int left, int top, int right, int bottom) {
		setCompoundDrawablesWithIntrinsicBounds(left != 0 ? getContext().getDrawable(left) : null,
		                                        top != 0 ? getContext().getDrawable(top) : null,
		                                        right != 0 ? getContext().getDrawable(right) : null,
		                                        bottom != 0 ? getContext().getDrawable(bottom) : null);
	}

	public void setCompoundDrawablesWithIntrinsicBounds(Drawable left, Drawable top, Drawable right, Drawable bottom) {
		for (Drawable drawable : new Drawable[] {left, top, right, bottom})
			if (drawable != null)
				drawable.setBounds(0, 0, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
		setCompoundDrawables(left, top, right, bottom);
	}

	public void setHint(CharSequence s) {
		hint = s;
		showHintIfEmpty();
	}

	/* the label shows the hint of an empty TextView; getText() still returns the empty text */
	private void showHintIfEmpty() {
		if (hint == null)
			return;
		boolean empty = text == null || text.length() == 0;
		if (empty)
			native_setText(hint.toString());
		ColorStateList color = empty && hintColors != null ? hintColors : colors;
		if (color != null)
			applyTextColor(color.getColorForState(getDrawableState(), color.getDefaultColor()));
	}

	public Drawable[] getCompoundDrawablesRelative() {
		return getCompoundDrawables();
	}

	public Drawable[] getCompoundDrawables() {
		return new Drawable[] {drawableLeft, drawableTop, drawableRight, drawableBottom};
	}

	public void setTextAppearance(int appearance) {
		TypedArray aa = getContext().obtainStyledAttributes(appearance, com.android.internal.R.styleable.TextAppearance);
		if (aa.hasValue(com.android.internal.R.styleable.TextAppearance_textColor))
			setTextColor(aa.getColorStateList(com.android.internal.R.styleable.TextAppearance_textColor));
		if (aa.hasValue(com.android.internal.R.styleable.TextAppearance_textSize))
			setRawTextSize(aa.getDimensionPixelSize(com.android.internal.R.styleable.TextAppearance_textSize, 10));
		Typeface font = typeface;
		int style = getTypefaceStyle();
		if (aa.hasValue(com.android.internal.R.styleable.TextAppearance_fontFamily)) {
			Typeface family = getFontFamily(aa, com.android.internal.R.styleable.TextAppearance_fontFamily);
			if (family != null)
				font = family;
		}
		if (aa.hasValue(com.android.internal.R.styleable.TextAppearance_textStyle))
			style = aa.getInt(com.android.internal.R.styleable.TextAppearance_textStyle, Typeface.NORMAL);
		if (font != typeface || style != getTypefaceStyle())
			setTypeface(font, style);
		if (aa.hasValue(com.android.internal.R.styleable.TextAppearance_textAllCaps))
			setAllCaps(aa.getBoolean(com.android.internal.R.styleable.TextAppearance_textAllCaps, false));
		aa.recycle();
	}

	/* android:fontFamily is a font resource or the name of a family */
	private static Typeface getFontFamily(TypedArray a, int index) {
		TypedValue value = a.peekValue(index);
		if (value == null)
			return null;
		if (value.resourceId != 0 && value.string != null && value.string.toString().startsWith("res/")) {
			try {
				return a.getFont(index);
			} catch (RuntimeException e) {
				e.printStackTrace();
				return null;
			}
		}
		String name = a.getString(index);
		return name != null ? Typeface.create(name, Typeface.NORMAL) : null;
	}

	public int length() {
		return getText().length();
	}

	public void setHighlightColor(int color) { highlightColor = color; }

	public Editable getEditableText() {
		return new SpannableStringBuilder(getText());
	}

	public int getMaxWidth() { return 1000; }

	public void nullLayouts() {}

	public void setLinkTextColor(int color) {}

	private ActionMode.Callback customSelectionActionModeCallback;

	/* GTK shows its own selection menu, so the callback is only kept */
	public void setCustomSelectionActionModeCallback(ActionMode.Callback actionModeCallback) {
		customSelectionActionModeCallback = actionModeCallback;
	}

	public ActionMode.Callback getCustomSelectionActionModeCallback() {
		return customSelectionActionModeCallback;
	}

	/* the text is edited by GTK, which batches on its own */
	public void beginBatchEdit() {}

	public void endBatchEdit() {}

	protected void onSelectionChanged(int selStart, int selEnd) {}

	public boolean isHorizontallyScrollable() {
		return getHorizontallyScrolling();
	}

	public ColorStateList getHintTextColors() {
		return hintColors;
	}

	/* line height and baselines are layout hints GTK's label does not take */
	public void setLineHeight(int unit, float lineHeight) {}

	public void setFirstBaselineToTopHeight(int firstBaselineToTopHeight) {}

	public void setLastBaselineToBottomHeight(int lastBaselineToBottomHeight) {}

	public void setMaxEms(int maxEms) {
		this.maxEms = maxEms;
		requestLayout();
	}

	public void setMinEms(int minEms) {
		this.minEms = minEms;
		requestLayout();
	}

	/* exactly this many ems wide; ING's field for the code of a text message calls it */
	public void setEms(int ems) {
		minEms = maxEms = ems;
		requestLayout();
	}

	public int getMinEms() { return minEms; }

	public void setPrivateImeOptions(String type) {}

	public boolean setFontVariationSettings(String fontVariationSettings) {
		fontVariationSettingsValue = fontVariationSettings;
		return false;
	}

	public void setCompoundDrawableTintMode(android.graphics.PorterDuff.Mode tintMode) {}

	public void setTextLocales(LocaleList locales) {
		if (locales != null && locales.size() > 0)
			setTextLocale(locales.get(0));
	}

	public int getAutoSizeTextType() {
		return 0; // AUTO_SIZE_TEXT_TYPE_NONE
	}

	public int getExtendedPaddingTop() { return 0; }

	/**
	 * Sets the input type without changing the transformation method.
	 */
	public void setRawInputType(int type) {
		inputType = type;
		onInputTypeChanged();
	}

	void onInputTypeChanged() {}

	void setKeyListenerOnly(KeyListener keyListener) {
		this.keyListener = keyListener;
	}

	public TextUtils.TruncateAt getEllipsize() { return null; }

	public void setLines(int lines) {
		setMaxLines(lines);
	}

	public int getMinLines() {
		return -1;
	}

	public void setMinLines(int lines) {}

	public void setSelectAllOnFocus(boolean selectAllOnFocus) {}

	public int getCompoundDrawablePadding() { return compound_drawable_padding; }

	public int getPaintFlags() { return 0; }

	public void setPaintFlags(int flags) {}

	public int getLineHeight() {
		android.graphics.Paint.FontMetricsInt metrics = paint.getFontMetricsInt();
		return metrics.descent - metrics.ascent;
	}

	public int getMaxHeight() {
		return -1;
	}

	public boolean isAllCaps() { return false; }

	public int getAutoSizeStepGranularity() {
		return -1;
	}

	public void setAutoSizeTextTypeUniformWithPresetSizes(int[] presetSizes, int unit) {}

	public void setCompoundDrawableTintList(ColorStateList tint) {}

	public int getHyphenationFrequency() {
		return hyphenation_frequency;
	}

	public void setHyphenationFrequency(int hyphenationFrequency) {
		hyphenation_frequency = hyphenationFrequency;
	}

	public boolean getIncludeFontPadding() { return include_padding; }

	public void setIncludeFontPadding(boolean includePadding) {
		include_padding = includePadding;
	}

	public float getLineSpacingExtra() { return 0.f; }

	public float getLineSpacingMultiplier() { return 1.f; }

	public TextDirectionHeuristic getTextDirectionHeuristic() {
		return TextDirectionHeuristics.LTR;
	}

	public Bundle getInputExtras(boolean key) {
		return new Bundle();
	}

	private CharSequence error;

	public void setError(CharSequence error) {
		System.out.println("ERROR: " + error);
		this.error = error;
	}

	public CharSequence getError() {
		return error;
	}

	private Locale textLocale;

	public void setTextLocale(Locale locale) {
		textLocale = locale;
	}

	public Locale getTextLocale() {
		return textLocale != null ? textLocale : Locale.getDefault();
	}

	public void setImeHintLocales(LocaleList hintLocales) {}

	// text is not auto-sized, like setAutoSizeTextTypeUniformWithPresetSizes
	public void setAutoSizeTextTypeWithDefaults(int autoSizeTextType) {}

	public void setAutoSizeTextTypeUniformWithConfiguration(int autoSizeMinTextSize, int autoSizeMaxTextSize, int autoSizeStepGranularity, int unit) {}

	public void setLineBreakWordStyle(int lineBreakWordStyle) {}

	public int getTotalPaddingLeft() { return 0; }

	public int getTotalPaddingTop() { return 0; }

	public int getTotalPaddingRight() { return 0; }

	public int getTotalPaddingBottom() { return 0; }

	public int getImeOptions() { return 0; }

	public void setShadowLayer(float radius, float dx, float dy, int color) {
		shadowRadius = radius;
		shadowDx = dx;
		shadowDy = dy;
		shadowColor = color;
	}

	public int getBreakStrategy() {
		return break_strategy;
	}

	public void setBreakStrategy(int strategy) {
		break_strategy = strategy;
	}

	public void clearComposingText() {}

	/**
	 * Sets the key listener; like on Android, the input type becomes the
	 * listener's (or TYPE_NULL without one), the transformation method stays.
	 */
	public void setKeyListener(KeyListener keyListener) {
		setKeyListenerOnly(keyListener);
		inputType = keyListener != null ? keyListener.getInputType() : InputType.TYPE_NULL;
		onInputTypeChanged();
		setInputTypeSingleLine(singleLine);
	}

	public int getAutoLinkMask() { return 0; }

	public void setWidth(int width) {}
	public void setHeight(int height) {}

	public void setFreezesText(boolean freezesText) {}

	public void setLetterSpacing(float letterSpacing) {}

	public void setMarqueeRepeatLimit(int marqueeLimit) {}

	public void setShowSoftInputOnFocus(boolean showSoftInputOnFocus) { this.showSoftInputOnFocus = showSoftInputOnFocus; }

	public void setCustomInsertionActionModeCallback(ActionMode.Callback actionModeCallback) {}

	public void setJustificationMode(int justificationMode) {}


	public int getJustificationMode() {
		return 0; // JUSTIFICATION_MODE_NONE
	}

	public void setImeActionLabel(CharSequence label, int actionId) {}

	public int getExtendedPaddingBottom() { return 0; }

	public boolean hasSelection() { return false; }

	@UnsupportedAppUsage /* androidx ACTVAutoSizeHelper seems to love this */
	/* Copyright (C) 2006 The Android Open Source Project */
	private Layout.Alignment getLayoutAlignment() {
		Layout.Alignment alignment;
		switch (getTextAlignment()) {
			case TEXT_ALIGNMENT_GRAVITY:
				switch (gravity & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) {
					case Gravity.START:
						alignment = Layout.Alignment.ALIGN_NORMAL;
						break;
					case Gravity.END:
						alignment = Layout.Alignment.ALIGN_OPPOSITE;
						break;
					case Gravity.LEFT:
						alignment = Layout.Alignment.ALIGN_LEFT;
						break;
					case Gravity.RIGHT:
						alignment = Layout.Alignment.ALIGN_RIGHT;
						break;
					case Gravity.CENTER_HORIZONTAL:
						alignment = Layout.Alignment.ALIGN_CENTER;
						break;
					default:
						alignment = Layout.Alignment.ALIGN_NORMAL;
						break;
				}
				break;
			case TEXT_ALIGNMENT_TEXT_START:
				alignment = Layout.Alignment.ALIGN_NORMAL;
				break;
			case TEXT_ALIGNMENT_TEXT_END:
				alignment = Layout.Alignment.ALIGN_OPPOSITE;
				break;
			case TEXT_ALIGNMENT_CENTER:
				alignment = Layout.Alignment.ALIGN_CENTER;
				break;
			case TEXT_ALIGNMENT_VIEW_START:
				alignment = (getLayoutDirection() == LAYOUT_DIRECTION_RTL) ? Layout.Alignment.ALIGN_RIGHT : Layout.Alignment.ALIGN_LEFT;
				break;
			case TEXT_ALIGNMENT_VIEW_END:
				alignment = (getLayoutDirection() == LAYOUT_DIRECTION_RTL) ? Layout.Alignment.ALIGN_LEFT : Layout.Alignment.ALIGN_RIGHT;
				break;
			case TEXT_ALIGNMENT_INHERIT:
				// This should never happen as we have already resolved the text alignment
				// but better safe than sorry so we just fall through
			default:
				alignment = Layout.Alignment.ALIGN_NORMAL;
				break;
		}
		return alignment;
	}

	private float text_scale_x = 1.0f;

	/* stored only: the GTK label is not stretched horizontally */
	public void setTextScaleX(float size) {
		text_scale_x = size;
	}

	public float getTextScaleX() {
		return text_scale_x;
	}

	/* Members Instagram uses; stored or answered like a plain, non-auto-sized TextView */
	private String fontFeatureSettings;
	private String fontVariationSettingsValue;
	private float shadowRadius, shadowDx, shadowDy;
	private int shadowColor;
	private int highlightColor = 0x6633B5E5;
	private int maxEms = -1;
	private int minEms = -1;
	private boolean showSoftInputOnFocus = true;
	private Drawable textCursorDrawable;

	public void setFontFeatureSettings(String fontFeatureSettings) {
		this.fontFeatureSettings = fontFeatureSettings;
		getPaint().setFontFeatureSettings(fontFeatureSettings);
	}

	public String getFontFeatureSettings() { return fontFeatureSettings; }

	public String getFontVariationSettings() { return fontVariationSettingsValue; }

	public float getShadowRadius() { return shadowRadius; }
	public float getShadowDx() { return shadowDx; }
	public float getShadowDy() { return shadowDy; }
	public int getShadowColor() { return shadowColor; }

	public int getHighlightColor() { return highlightColor; }

	public int getMaxEms() { return maxEms; }

	public boolean getShowSoftInputOnFocus() { return showSoftInputOnFocus; }

	public int getCompoundPaddingStart() { return getCompoundPaddingLeft(); }
	public int getCompoundPaddingEnd() { return getCompoundPaddingRight(); }

	public int getCurrentHintTextColor() {
		ColorStateList hints = getHintTextColors();
		return hints != null ? hints.getColorForState(getDrawableState(), hints.getDefaultColor()) : getCurrentTextColor();
	}

	public int getAutoSizeMinTextSize() { return -1; }
	public int getAutoSizeMaxTextSize() { return -1; }
	public int[] getAutoSizeTextAvailableSizes() { return new int[0]; }

	public int getAutofillType() { return isEnabled() ? AUTOFILL_TYPE_TEXT : AUTOFILL_TYPE_NONE; }

	protected MovementMethod getDefaultMovementMethod() { return null; }

	public int getImeActionId() { return 0; }

	public int getLineBounds(int line, android.graphics.Rect bounds) {
		Layout layout = getLayout();
		int top = 0, bottom = getLineHeight();
		if (layout != null) {
			top = layout.getLineTop(line);
			bottom = layout.getLineBottom(line);
		}
		if (bounds != null)
			bounds.set(getPaddingLeft(), getPaddingTop() + top, getWidth() - getPaddingRight(), getPaddingTop() + bottom);
		return getPaddingTop() + bottom;
	}

	public int getOffsetForPosition(float x, float y) {
		Layout layout = getLayout();
		if (layout == null)
			return -1;
		int line = layout.getLineForVertical((int)Math.max(0, y - getTotalPaddingTop()));
		return layout.getOffsetForHorizontal(line, Math.max(0, x - getTotalPaddingLeft()));
	}

	public Drawable getTextCursorDrawable() { return textCursorDrawable; }

	public void setTextCursorDrawable(Drawable textCursorDrawable) { this.textCursorDrawable = textCursorDrawable; }

	public void setTextCursorDrawable(int textCursorDrawable) {
		setTextCursorDrawable(textCursorDrawable != 0 ? getContext().getDrawable(textCursorDrawable) : null);
	}

	public void setError(CharSequence error, Drawable icon) { setError(error); }

	private boolean fallbackLineSpacing = true;

	public void setFallbackLineSpacing(boolean enabled) { fallbackLineSpacing = enabled; }

	public boolean isFallbackLineSpacing() { return fallbackLineSpacing; }

	public void setLineHeight(int lineHeight) {}

	public final void setTextKeepState(CharSequence text) { setText(text); }

	public boolean onPreDraw() { return true; }

	public boolean onPrivateIMECommand(String action, Bundle data) { return false; }
}
