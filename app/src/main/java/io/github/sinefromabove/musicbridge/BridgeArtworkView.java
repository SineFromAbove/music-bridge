package io.github.sinefromabove.musicbridge;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/** Original vector artwork: a sound wave crossing a soft, expressive four-leaf shape. */
public final class BridgeArtworkView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private static final int[] HEIGHTS = {10, 26, 45, 30, 14};
    public BridgeArtworkView(Context context, AttributeSet attrs) {
        super(context, attrs);
        for (int i = 0; i <= 180; i++) {
            double angle = i * Math.PI * 2 / 180;
            float radius = (float) (48 + 7 * Math.cos(4 * angle));
            float x = radius * (float) Math.cos(angle), y = radius * (float) Math.sin(angle);
            if (i == 0) shape.moveTo(x, y); else shape.lineTo(x, y);
        }
        shape.close();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        float size = Math.min(getWidth(), getHeight());
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(size / 132f, size / 132f);
        paint.setColor(0xFF6AE8EE); paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(shape, paint);
        paint.setColor(0xFF073B43); paint.setStrokeWidth(7); paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < HEIGHTS.length; i++) {
            float x = (i - 2) * 13;
            canvas.drawLine(x, -HEIGHTS[i] / 2f, x, HEIGHTS[i] / 2f, paint);
        }
        canvas.restore();
    }
}
