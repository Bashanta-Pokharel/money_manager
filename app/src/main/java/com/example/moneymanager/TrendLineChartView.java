package com.example.moneymanager;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.List;

/**
 * Smooth expense trend line and area chart.
 */
public class TrendLineChartView extends View {
    public static final class Point {
        public final String label;
        public final long value;

        public Point(String label, long value) {
            this.label = label;
            this.value = value;
        }
    }

    private final List<Point> points = new ArrayList<>();
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotCenterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private int accentColor;

    public TrendLineChartView(Context context) { super(context); init(context); }
    public TrendLineChartView(Context context, AttributeSet attrs) { super(context, attrs); init(context); }
    public TrendLineChartView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); init(context); }

    private void init(Context context) {
        float density = getResources().getDisplayMetrics().density;
        accentColor = ContextCompat.getColor(context, R.color.brand);

        gridPaint.setColor(ContextCompat.getColor(context, R.color.line));
        gridPaint.setStrokeWidth(1f * density);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.8f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(accentColor);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(accentColor);

        dotCenterPaint.setStyle(Paint.Style.FILL);
        dotCenterPaint.setColor(ContextCompat.getColor(context, R.color.card_surface));

        labelPaint.setColor(ContextCompat.getColor(context, R.color.muted));
        labelPaint.setTextSize(10.5f * density);
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<Point> data) {
        points.clear();
        if (data != null) points.addAll(data);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (points.isEmpty()) {
            canvas.drawText("No spending data for this period", w / 2f, h / 2f, labelPaint);
            return;
        }

        float topPad = 14f * density;
        float bottomPad = 28f * density;
        float leftPad = 18f * density;
        float rightPad = 18f * density;
        float chartH = Math.max(1f, h - topPad - bottomPad);
        float chartW = Math.max(1f, w - leftPad - rightPad);

        for (int i = 0; i <= 3; i++) {
            float y = topPad + (chartH * i / 3f);
            canvas.drawLine(leftPad, y, w - rightPad, y, gridPaint);
        }

        long max = 1L;
        for (Point p : points) max = Math.max(max, p.value);

        int n = points.size();
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = n == 1 ? leftPad + chartW / 2f : leftPad + (chartW * i / (float) (n - 1));
            ys[i] = topPad + chartH - (points.get(i).value / (float) max) * (chartH - 6f * density);
        }

        linePath.reset();
        fillPath.reset();
        linePath.moveTo(xs[0], ys[0]);
        fillPath.moveTo(xs[0], topPad + chartH);
        fillPath.lineTo(xs[0], ys[0]);

        for (int i = 1; i < n; i++) {
            float midX = (xs[i - 1] + xs[i]) / 2f;
            linePath.cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i]);
            fillPath.cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i]);
        }
        fillPath.lineTo(xs[n - 1], topPad + chartH);
        fillPath.close();

        int topAlpha = (accentColor & 0x00FFFFFF) | 0x44000000;
        int bottomAlpha = (accentColor & 0x00FFFFFF);
        fillPaint.setShader(new LinearGradient(0, topPad, 0, topPad + chartH, topAlpha, bottomAlpha, Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);

        int step = Math.max(1, (int) Math.ceil(n / 6.0));
        for (int i = 0; i < n; i++) {
            canvas.drawCircle(xs[i], ys[i], 4.2f * density, dotPaint);
            canvas.drawCircle(xs[i], ys[i], 2f * density, dotCenterPaint);
            if (i == 0 || i == n - 1 || i % step == 0) {
                canvas.drawText(points.get(i).label, xs[i], h - 8f * density, labelPaint);
            }
        }
    }
}
