package com.example.moneymanager;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.List;

/**
 * Clean ring/donut chart for category-wise spending breakdown.
 */
public class CategoryDonutChartView extends View {
    public static final class Slice {
        public final String label;
        public final long amount;
        public final int color;

        public Slice(String label, long amount, int color) {
            this.label = label;
            this.amount = amount;
            this.color = color;
        }
    }

    private final List<Slice> slices = new ArrayList<>();
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerValuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private String centerTitle = "Total spent";
    private String centerValue = "—";

    public CategoryDonutChartView(Context context) { super(context); init(context); }
    public CategoryDonutChartView(Context context, AttributeSet attrs) { super(context, attrs); init(context); }
    public CategoryDonutChartView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); init(context); }

    private void init(Context context) {
        float density = getResources().getDisplayMetrics().density;
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(22f * density);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);

        bgRingPaint.setStyle(Paint.Style.STROKE);
        bgRingPaint.setStrokeWidth(22f * density);
        bgRingPaint.setColor(ContextCompat.getColor(context, R.color.line));

        centerTitlePaint.setColor(ContextCompat.getColor(context, R.color.muted));
        centerTitlePaint.setTextSize(11f * density);
        centerTitlePaint.setTextAlign(Paint.Align.CENTER);

        centerValuePaint.setColor(ContextCompat.getColor(context, R.color.ink));
        centerValuePaint.setTextSize(15f * density);
        centerValuePaint.setFakeBoldText(true);
        centerValuePaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<Slice> data, String title, String value) {
        slices.clear();
        if (data != null) slices.addAll(data);
        centerTitle = title;
        centerValue = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float stroke = 22f * density;
        float size = Math.min(w, h) - stroke - 16f * density;
        if (size <= 0) return;
        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        oval.set(left, top, left + size, top + size);

        long total = 0L;
        for (Slice s : slices) total += s.amount;

        if (total <= 0) {
            canvas.drawArc(oval, 0, 360, false, bgRingPaint);
            canvas.drawText("No expenses yet", w / 2f, h / 2f + 4f * density, centerTitlePaint);
            return;
        }

        float startAngle = -90f;
        float gapAngle = slices.size() > 1 ? 2f : 0f;
        for (Slice s : slices) {
            if (s.amount <= 0) continue;
            float sweep = (s.amount / (float) total) * 360f;
            float drawSweep = Math.max(1f, sweep - gapAngle);
            arcPaint.setColor(s.color);
            canvas.drawArc(oval, startAngle, drawSweep, false, arcPaint);
            startAngle += sweep;
        }

        float cy = h / 2f;
        canvas.drawText(centerTitle, w / 2f, cy - 6f * density, centerTitlePaint);
        canvas.drawText(centerValue, w / 2f, cy + 14f * density, centerValuePaint);
    }
}
