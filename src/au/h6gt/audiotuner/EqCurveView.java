package au.h6gt.audiotuner;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

public final class EqCurveView extends View {
    public interface Listener {
        void onBandSelected(int band);
        void onBandChanged(int band, float hz, float db);
    }

    private static final float LOG_MIN = (float) Math.log10(20.0);
    private static final float LOG_MAX = (float) Math.log10(20000.0);

    private final float[] hz = { 75f, 250f, 9000f };
    private final float[] q = { 0.6f, 1.0f, 0.6f };
    private final float[] db = { 3.5f, -2.5f, 2.5f };
    private final float[] minHz = { 20f, 150f, 1000f };
    private final float[] maxHz = { 200f, 2500f, 12000f };
    private final float[] stepHz = { 10f, 50f, 500f };
    private final float[] minDb = { -6f, -6f, -6f };
    private final float[] maxDb = { 10f, 14f, 10f };

    private int activeBand = 0;
    private int draggingBand = -1;
    private Listener listener;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zeroPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crosshairPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curvePath = new Path();
    private final Path fillPath = new Path();

    public EqCurveView(Context context) {
        super(context);
        float d = getResources().getDisplayMetrics().density;

        gridPaint.setColor(0xFF1F242B);
        gridPaint.setStrokeWidth(1f * d);

        zeroPaint.setColor(0xFF333B45);
        zeroPaint.setStrokeWidth(1.2f * d);

        crosshairPaint.setColor(0x45D32F2F);
        crosshairPaint.setStrokeWidth(1.2f * d);

        labelPaint.setColor(0xFF9AA7B2);
        labelPaint.setTextSize(13f * d);

        glowPaint.setColor(0x3AE53935);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(6.5f * d);

        curvePaint.setColor(0xFFD32F2F);
        curvePaint.setStyle(Paint.Style.STROKE);
        curvePaint.setStrokeWidth(2.6f * d);

        fillPaint.setStyle(Paint.Style.FILL);

        nodePaint.setStyle(Paint.Style.FILL);
        ringPaint.setColor(0xFFE53935);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(2f * d);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setState(int activeBand,
                         float bHz, float bQ, float bDb,
                         float mHz, float mQ, float mDb,
                         float tHz, float tQ, float tDb) {
        this.activeBand = activeBand;
        hz[0] = bHz; q[0] = bQ; db[0] = bDb;
        hz[1] = mHz; q[1] = mQ; db[1] = mDb;
        hz[2] = tHz; q[2] = tQ; db[2] = tDb;
        invalidate();
    }

    private float xOf(float freq, int w) {
        float pad = 16f;
        return pad + ((float) Math.log10(freq) - LOG_MIN) / (LOG_MAX - LOG_MIN) * (w - 2f * pad);
    }

    private float yOf(float gainDb, int h) {
        float usableTop = 14f;
        float usableBottom = h - 22f;
        float mid = (usableTop + usableBottom) * 0.5f;
        float span = (usableBottom - usableTop) * 0.5f;
        return Math.max(usableTop, Math.min(usableBottom, mid - (gainDb / 15f) * span));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float zeroY = yOf(0f, h);

        float[] gridFreqs = { 100f, 1000f, 10000f };
        String[] gridLabels = { "100 Hz", "1 kHz", "10 kHz" };
        for (int i = 0; i < gridFreqs.length; i++) {
            float gx = xOf(gridFreqs[i], w);
            canvas.drawLine(gx, 8f, gx, h - 20f, gridPaint);
            canvas.drawText(gridLabels[i], gx - 16f * d, h - 5f * d, labelPaint);
        }
        canvas.drawLine(12f, zeroY, w - 12f, zeroY, zeroPaint);

        curvePath.reset();
        fillPath.reset();
        int startX = 16;
        int endX = w - 16;
        for (int px = startX; px <= endX; px += 4) {
            float frac = (float) (px - startX) / Math.max(1, endX - startX);
            float f = (float) Math.pow(10.0, LOG_MIN + frac * (LOG_MAX - LOG_MIN));
            float sum = 0f;
            for (int i = 0; i < 3; i++) {
                double oct = Math.log(f / Math.max(1f, hz[i])) / Math.log(2.0);
                double sigma = 0.55 / Math.max(0.15, q[i]);
                sum += db[i] * (float) Math.exp(-(oct * oct) / (2.0 * sigma * sigma));
            }
            float py = yOf(sum, h);
            if (px == startX) {
                curvePath.moveTo(px, py);
                fillPath.moveTo(px, zeroY);
                fillPath.lineTo(px, py);
            } else {
                curvePath.lineTo(px, py);
                fillPath.lineTo(px, py);
            }
        }
        fillPath.lineTo(endX, zeroY);
        fillPath.close();

        float activeX = xOf(hz[activeBand], w);
        canvas.drawLine(activeX, 8f, activeX, h - 20f, crosshairPaint);

        fillPaint.setShader(new LinearGradient(0f, 12f, 0f, h - 20f,
                0x36C62828, 0x06B71C1C, Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(curvePath, glowPaint);
        canvas.drawPath(curvePath, curvePaint);

        for (int i = 0; i < 3; i++) {
            float nx = xOf(hz[i], w);
            float ny = yOf(db[i], h);
            float r = (i == activeBand ? 9f : 6f) * d;
            nodePaint.setColor(i == activeBand ? 0xFFF2F5F7 : 0xFF606C78);
            canvas.drawCircle(nx, ny, r, nodePaint);
            if (i == activeBand) {
                canvas.drawCircle(nx, ny, r + 1.5f * d, ringPaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return false;

        float x = event.getX();
        float y = event.getY();
        float hitRadius = 36f * getResources().getDisplayMetrics().density;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                int best = -1;
                float bestDist = hitRadius;
                for (int i = 0; i < 3; i++) {
                    float dist = (float) Math.hypot(x - xOf(hz[i], w), y - yOf(db[i], h));
                    if (dist < bestDist) {
                        bestDist = dist;
                        best = i;
                    }
                }
                if (best >= 0) {
                    draggingBand = best;
                    activeBand = best;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    if (listener != null) listener.onBandSelected(best);
                    updateFromTouch(best, x, y, w, h);
                    return true;
                }
                return false;

            case MotionEvent.ACTION_MOVE:
                if (draggingBand >= 0) {
                    updateFromTouch(draggingBand, x, y, w, h);
                    return true;
                }
                return false;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (draggingBand >= 0) {
                    draggingBand = -1;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                }
                return false;
        }
        return super.onTouchEvent(event);
    }

    private void updateFromTouch(int band, float x, float y, int w, int h) {
        float pad = 16f;
        float fracX = Math.max(0f, Math.min(1f, (x - pad) / Math.max(1f, w - 2f * pad)));
        float rawHz = (float) Math.pow(10.0, LOG_MIN + fracX * (LOG_MAX - LOG_MIN));
        float snappedHz = Math.round(rawHz / stepHz[band]) * stepHz[band];
        snappedHz = Math.max(minHz[band], Math.min(maxHz[band], snappedHz));

        float usableTop = 14f;
        float usableBottom = h - 22f;
        float mid = (usableTop + usableBottom) * 0.5f;
        float span = (usableBottom - usableTop) * 0.5f;
        float rawDb = ((mid - y) / Math.max(1f, span)) * 15f;
        float snappedDb = Math.round(rawDb * 2f) / 2f;
        snappedDb = Math.max(minDb[band], Math.min(maxDb[band], snappedDb));

        hz[band] = snappedHz;
        db[band] = snappedDb;
        invalidate();
        if (listener != null) listener.onBandChanged(band, snappedHz, snappedDb);
    }
}
