package org.jellyfin.androidtv.android51;

import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristic;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;

import java.lang.reflect.Constructor;

public final class StaticLayoutBuilder {
	/** The only one with a maximum of lines. It isn't public, but it is there in all of Android 5. */
	private static final Constructor<StaticLayout> CONSTRUCTOR;

	static {
		try {
			CONSTRUCTOR = StaticLayout.class.getConstructor(CharSequence.class, int.class, int.class, TextPaint.class, int.class, Layout.Alignment.class, TextDirectionHeuristic.class,
				float.class, float.class, boolean.class, TextUtils.TruncateAt.class, int.class, int.class);
		} catch (NoSuchMethodException e) {
			throw new IllegalStateException(e);
		}
	}

	private final CharSequence text;
	private final int start;
	private final int end;
	private final TextPaint paint;
	private final int width;
	private Layout.Alignment alignment = Layout.Alignment.ALIGN_NORMAL;
	private TextDirectionHeuristic direction = TextDirectionHeuristics.FIRSTSTRONG_LTR;
	private float spacingAdd = 0;
	private float spacingMultiplier = 1;
	private boolean includePad = true;
	private TextUtils.TruncateAt ellipsize;
	private int ellipsizedWidth;
	private int maxLines = Integer.MAX_VALUE;

	private StaticLayoutBuilder(CharSequence text, int start, int end, TextPaint paint, int width) {
		this.text = text;
		this.start = start;
		this.end = end;
		this.paint = paint;
		this.width = width;
		this.ellipsizedWidth = width;
	}

	public static StaticLayoutBuilder obtain(CharSequence text, int start, int end, TextPaint paint, int width) {
		return new StaticLayoutBuilder(text, start, end, paint, width);
	}

	public StaticLayoutBuilder setAlignment(Layout.Alignment alignment) {
		this.alignment = alignment;
		return this;
	}

	public StaticLayoutBuilder setTextDirection(TextDirectionHeuristic direction) {
		this.direction = direction;
		return this;
	}

	public StaticLayoutBuilder setLineSpacing(float add, float multiplier) {
		this.spacingAdd = add;
		this.spacingMultiplier = multiplier;
		return this;
	}

	public StaticLayoutBuilder setIncludePad(boolean includePad) {
		this.includePad = includePad;
		return this;
	}

	public StaticLayoutBuilder setEllipsize(TextUtils.TruncateAt ellipsize) {
		this.ellipsize = ellipsize;
		return this;
	}

	public StaticLayoutBuilder setEllipsizedWidth(int width) {
		this.ellipsizedWidth = width;
		return this;
	}

	public StaticLayoutBuilder setMaxLines(int maxLines) {
		this.maxLines = maxLines;
		return this;
	}

	public StaticLayoutBuilder setBreakStrategy(int strategy) {
		return this;
	}

	public StaticLayoutBuilder setHyphenationFrequency(int frequency) {
		return this;
	}

	public StaticLayoutBuilder setIndents(int[] left, int[] right) {
		return this;
	}

	public StaticLayout build() {
		try {
			return CONSTRUCTOR.newInstance(text, start, end, paint, width, alignment, direction, spacingMultiplier, spacingAdd, includePad, ellipsize, ellipsizedWidth, maxLines);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
