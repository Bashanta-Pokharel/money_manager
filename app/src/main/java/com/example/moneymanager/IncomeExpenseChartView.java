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
 * Grouped bar chart comparing Income vs Expenses across periods.
 */
public class IncomeExpenseChartView extends View {
    public static final class BarEntry {
        public final String label;
        public final long income;
        public final long expense;

        public BarEntry(String label, long income, long expense) {
            this.label = label;
            this.income = income;
            this.expense = expense;
        }
    }

    private final List<BarEntry> entries = new ArrayList<>();
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint incomePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint expensePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public IncomeExpenseChartView(Context context) { super(context); init(context); }
    public IncomeExpenseChartView(Context context, AttributeSet attrs) { super(context, attrs); init(context); }
    public IncomeExpenseChartView(Context context, AttributeSet attrs, int defStyle) { super(context, attrs, defStyle); init(context); }

    private void init(Context context) {
        float density = getResources().getDisplayMetrics().density;
        gridPaint.setColor(ContextCompat.getColor(context, R.color.line));
        gridPaint.setStrokeWidth(1f * density);

        incomePaint.setColor(ContextCompat.getColor(context, R.color.credit));
        expensePaint.setColor(ContextCompat.getColor(context, R.color.debit));

        textPaint.setColor(ContextCompat.getColor(context, R.color.muted));
        textPaint.setTextSize(11f * density);
        textPaint.setTextAlign(Paint.Align.CENTER);

        valuePaint.setColor(ContextCompat.getColor(context, R.color.ink));
        valuePaint.setTextSize(11f * density);
        valuePaint.setTextAlign(Paint.Align.LEFT);
    }

    public void setData(List<BarEntry> data) {
        entries.clear();
        if (data != null) entries.addAll(data);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (entries.isEmpty()) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("Add transactions to see income vs expense trends", w / 2f, h / 2f, textPaint);
            return;
        }

        // Draw top legend
        float legendY = 14f * density;
        float boxSize = 10f * density;
        float startX = 12f * density;
        rect.set(startX, legendY - boxSize + 2f * density, startX + boxSize, legendY + 2f * density);
        canvas.drawRoundRect(rect, 3f * density, 3f * density, incomePaint);
        canvas.drawText("Income", startX + boxSize + 6f * density, legendY, valuePaint);

        float expX = startX + 76f * density;
        rect.set(expX, legendY - boxSize + 2f * density, expX + boxSize, legendY + 2f * density);
        canvas.drawRoundRect(rect, 3f * density, 3f * density, expensePaint);
        canvas.drawText("Expenses", expX + boxSize + 6f * density, legendY, valuePaint);

        float topPad = 32f * density;
        float bottomPad = 28f * density;
        float leftPad = 12f * density;
        float rightPad = 12f * density;
        float chartH = Math.max(1f, h - topPad - bottomPad);
        float chartW = Math.max(1f, w - leftPad - rightPad);

        // Horizontal grid lines
        for (int i = 0; i <= 3; i++) {
            float y = topPad + (chartH * i / 3f);
            canvas.drawLine(leftPad, y, w - rightPad, y, gridPaint);
        }

        long max = 1L;
        for (BarEntry e : entries) {
            max = Math.max(max, Math.max(e.income, e.expense));
        }

        int n = entries.size();
        float groupW = chartW / n;
        float barW = Math.min(20f * density, groupW * 0.30f);
        float gap = Math.min(6f * density, groupW * 0.08f);
        float radius = 5f * density;

        textPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            BarEntry e = entries.get(i);
            float centerX = leftPad + groupW * i + groupW / 2f;

            float incH = (e.income / (float) max) * (chartH - 4f * density);
            if (e.income > 0) incH = Math.max(incH, 4f * density);
            float incLeft = centerX - gap / 2f - barW;
            rect.set(incLeft, topPad + chartH - incH, incLeft + barW, topPad + chartH);
            canvas.drawRoundRect(rect, radius, radius, incomePaint);

            float expH = (e.expense / (float) max) * (chartH - 4f * density);
            if (e.expense > 0) expH = Math.max(expH, 4f * density);
            float expLeft = centerX + gap / 2f;
            rect.set(expLeft, topPad + chartH - expH, expLeft + barW, topPad + chartH);
            canvas.drawRoundRect(rect, radius, radius, expensePaint);

            canvas.drawText(e.label, centerX, h - 8f * density, textPaint);
        }
    }
}
