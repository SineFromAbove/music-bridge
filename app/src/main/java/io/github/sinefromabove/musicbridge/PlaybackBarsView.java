package io.github.sinefromabove.musicbridge;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

public final class PlaybackBarsView extends View {
    private static final float[] REST = {2, 7, 10, 4};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean playing;

    public PlaybackBarsView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(context.getColor(R.color.bridge_primary));
        paint.setStrokeWidth(3);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setPlaying(boolean active) {
        if (playing == active) return;
        playing = active;
        invalidate();
    }

    @Override public void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        boolean animate = playing && isShown() && getWindowVisibility() == VISIBLE
            && ValueAnimator.areAnimatorsEnabled();
        double phase = SystemClock.uptimeMillis() % 1200 / 1200.0 * 2 * Math.PI;
        canvas.save();
        canvas.scale(getWidth() / 28f, getHeight() / 28f);
        for (int i = 0; i < REST.length; i++) {
            float height = animate ? (float) (6 + 4 * Math.sin(phase + i * 1.7)) : REST[i];
            float x = 5 + i * 6;
            canvas.drawLine(x, 14 - height, x, 14 + height, paint);
        }
        canvas.restore();
        if (animate) postInvalidateOnAnimation();
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible) invalidate();
    }
}
