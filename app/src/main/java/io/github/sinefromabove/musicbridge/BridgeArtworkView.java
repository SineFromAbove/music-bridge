package io.github.sinefromabove.musicbridge;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;
import androidx.core.graphics.PathParser;

/** Animated home artwork, using the same car and musical notes as the launcher. */
public final class BridgeArtworkView extends View {
    private static final float CYCLE_MS = 3600f;
    private static final int AQUA = 0xFF6AE8EE;
    private static final int INK = 0xFF090E13;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path flower = new Path();
    private final Path car;
    private final Path lamp;
    private final Path[] notes;
    private final ValueAnimator loop = ValueAnimator.ofFloat(0f, 1f);
    private float phase;

    public BridgeArtworkView(Context context, AttributeSet attrs) {
        super(context, attrs);
        car = path(R.string.hero_car);
        lamp = path(R.string.logo_left_lamp);
        notes = new Path[]{path(R.string.logo_note_one), path(R.string.logo_note_pair),
            path(R.string.logo_note_small)};
        for (int i = 0; i <= 180; i++) {
            double angle = i * Math.PI * 2 / 180;
            double radius = 48 + 7 * Math.cos(4 * angle);
            float x = (float) (radius * Math.cos(angle));
            float y = (float) (radius * Math.sin(angle));
            if (i == 0) flower.moveTo(x, y); else flower.lineTo(x, y);
        }
        flower.close();
        loop.setDuration((long) CYCLE_MS);
        loop.setRepeatCount(ValueAnimator.INFINITE);
        loop.setInterpolator(new LinearInterpolator());
        loop.addUpdateListener(animation -> {
            phase = animation.getAnimatedFraction();
            invalidate();
        });
    }

    private Path path(int resource) {
        return PathParser.createPathFromPathData(getResources().getString(resource));
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible && ValueAnimator.areAnimatorsEnabled()) {
            if (!loop.isStarted()) loop.start();
        } else {
            stopMotion();
        }
    }

    @Override protected void onDetachedFromWindow() {
        stopMotion();
        super.onDetachedFromWindow();
    }

    private void stopMotion() {
        loop.cancel();
        phase = 0;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        float scale = Math.min(getWidth(), getHeight()) / 132f;
        canvas.scale(scale, scale);
        paint.setColor(AQUA);
        canvas.drawPath(flower, paint);

        // Logo coordinates use the original 1080-unit artboard.
        canvas.scale(.057f, .057f);
        canvas.translate(-540, -580);
        paint.setColor(INK);
        canvas.drawPath(car, paint);
        for (int i = 0; i < notes.length; i++) {
            double angle = 2 * Math.PI * (phase * 2 + i / 3.0);
            canvas.save();
            canvas.translate((float) Math.sin(angle) * 20,
                (float) (Math.cos(angle) - 1) * 63);
            canvas.drawPath(notes[i], paint);
            canvas.restore();
        }
        // Close only the left headlamp, then reveal its original contour.
        float millis = phase * CYCLE_MS;
        float closure = Math.min(1f, Math.min((millis - 2250) / 140, (2700 - millis) / 190));
        if (closure > 0) {
            canvas.drawPath(lamp, paint);
            canvas.scale(1, 1 - .92f * closure, 235, 646);
            paint.setColor(AQUA);
            canvas.drawPath(lamp, paint);
        }
        canvas.restore();
    }
}
