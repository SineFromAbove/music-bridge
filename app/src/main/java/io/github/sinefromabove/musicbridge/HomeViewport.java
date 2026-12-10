package io.github.sinefromabove.musicbridge;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

/** Fits the single home column inside the space left by the Android system bars. */
public final class HomeViewport extends FrameLayout {
    public HomeViewport(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int height = MeasureSpec.getSize(heightSpec);
        int availableWidth = Math.max(1, width - getPaddingLeft() - getPaddingRight());
        int availableHeight = Math.max(1, height - getPaddingTop() - getPaddingBottom());
        View column = getChildAt(0);
        column.measure(exact(availableWidth), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        float scale = Math.min(1f, (float) availableHeight / Math.max(1, column.getMeasuredHeight()));
        column.measure(exact(Math.round(availableWidth / scale)), exact(Math.round(availableHeight / scale)));
        column.setPivotX(0);
        column.setPivotY(0);
        column.setScaleX(scale);
        column.setScaleY(scale);
        setMeasuredDimension(width, height);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        View column = getChildAt(0);
        int x = getPaddingLeft();
        int y = getPaddingTop();
        column.layout(x, y, x + column.getMeasuredWidth(), y + column.getMeasuredHeight());
    }

    private static int exact(int pixels) {
        return MeasureSpec.makeMeasureSpec(pixels, MeasureSpec.EXACTLY);
    }
}
