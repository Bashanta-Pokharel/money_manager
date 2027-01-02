package com.example.moneymanager;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButtonToggleGroup;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public class AnalyticsFragment extends Fragment implements RefreshablePage {
    private static final int[] SLICE_PALETTE = {
            Color.rgb(22, 59, 138),
            Color.rgb(13, 148, 136),
            Color.rgb(217, 56, 72),
            Color.rgb(217, 119, 6),
            Color.rgb(99, 102, 241),
            Color.rgb(16, 185, 129),
            Color.rgb(236, 72, 153),
            Color.rgb(100, 116, 139)
    };

    private HostNavigator host;
    private View rootView;
    private int selectedPeriod = 0; // 0=Daily, 1=Weekly, 2=Monthly, 3=Yearly

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof HostNavigator) host = (HostNavigator) context;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        rootView = inflater.inflate(R.layout.page_reports, container, false);
        if (savedInstanceState != null) {
            selectedPeriod = savedInstanceState.getInt("selectedPeriod", 0);
        }

        rootView.findViewById(R.id.export_csv).setOnClickListener(v -> {
            if (host != null) host.launchCsvExport();
        });
        rootView.findViewById(R.id.export_pdf).setOnClickListener(v -> {
            if (host != null) host.launchPdfExport();
        });

        MaterialButtonToggleGroup toggle = rootView.findViewById(R.id.trend_period_toggle);
        int checkedId = selectedPeriod == 1 ? R.id.period_weekly
                : selectedPeriod == 2 ? R.id.period_monthly
                : selectedPeriod == 3 ? R.id.period_yearly : R.id.period_daily;
        toggle.check(checkedId);
        toggle.addOnButtonCheckedListener((group, id, isChecked) -> {
            if (!isChecked) return;
            if (id == R.id.period_daily) selectedPeriod = 0;
            else if (id == R.id.period_weekly) selectedPeriod = 1;
            else if (id == R.id.period_monthly) selectedPeriod = 2;
            else selectedPeriod = 3;
            refreshData();
        });

        refreshData();
        return rootView;
    }

    @Override
    public void refreshData() {
        if (rootView == null || host == null || !isAdded()) return;
        Context ctx = requireContext();
        MoneyDatabase db = host.db();
        List<Transaction> all = db.all();

        long totalInc = sum(all, "CREDIT", "");
        long totalExp = sum(all, "DEBIT", "");
        long balance = db.balance();

        String month = Money.date(System.currentTimeMillis()).substring(0, 7);
        long monthInc = sum(all, "CREDIT", month);
        long monthExp = sum(all, "DEBIT", month);
        long monthSavings = monthInc - monthExp;
        int savingsRate = monthInc > 0 ? (int) Math.round((monthSavings * 100.0) / monthInc) : 0;

        ((TextView) rootView.findViewById(R.id.report_totals)).setText(
                "Total Income:  " + Money.display(ctx, totalInc) + "\n"
                        + "Total Expenses:  " + Money.display(ctx, totalExp) + "\n"
                        + "Available Balance:  " + Money.display(ctx, balance));

        Map<String, Long> categories = new LinkedHashMap<>();
        Map<String, Long> payments = new LinkedHashMap<>();
        Map<String, Long> daily = new TreeMap<>(Collections.reverseOrder());
        Map<String, Long> weekly = new TreeMap<>(Collections.reverseOrder());
        Map<String, Long> monthly = new TreeMap<>(Collections.reverseOrder());
        Map<String, Long> yearly = new TreeMap<>(Collections.reverseOrder());

        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (Transaction t : all) {
            if (!"DEBIT".equals(t.type)) continue;
            add(categories, t.category, t.amount);
            add(payments, t.paymentMethod, t.amount);
            add(daily, t.date, t.amount);
            if (t.date.length() >= 7) add(monthly, t.date.substring(0, 7), t.amount);
            if (t.date.length() >= 4) add(yearly, t.date.substring(0, 4), t.amount);
            try {
                Date parsed = fmt.parse(t.date);
                if (parsed != null) {
                    Calendar week = Calendar.getInstance();
                    week.setTime(parsed);
                    week.setFirstDayOfWeek(Calendar.MONDAY);
                    week.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
                    add(weekly, fmt.format(week.getTime()), t.amount);
                }
            } catch (ParseException ignored) {}
        }

        String highestCat = categories.isEmpty()
                ? "None"
                : Collections.max(categories.entrySet(), Map.Entry.comparingByValue()).getKey();
        String topPayment = payments.isEmpty()
                ? "None"
                : Collections.max(payments.entrySet(), Map.Entry.comparingByValue()).getKey();

        ((TextView) rootView.findViewById(R.id.report_insights)).setText(
                "Highest spending category: " + highestCat + "\n"
                        + "Top payment method: " + topPayment + "\n"
                        + "This month's savings: " + (monthSavings < 0 ? "−" : "+") + Money.display(ctx, Math.abs(monthSavings))
                        + (monthInc > 0 ? " (" + savingsRate + "% of monthly income)" : ""));

        // Income vs Expense bar chart + current month comparison rows
        IncomeExpenseChartView incExpChart = rootView.findViewById(R.id.analytics_income_expense_chart);
        incExpChart.setData(DashboardFragment.buildMonthlyComparison(all, 6));

        Map<String, Long> comparison = new LinkedHashMap<>();
        comparison.put("This Month Income", monthInc);
        comparison.put("This Month Expenses", monthExp);
        renderProgressRows(ctx, rootView.findViewById(R.id.comparison_chart), comparison, 2);

        // Expense trend chart & breakdown for selected period
        Map<String, Long> activeMap = selectedPeriod == 1 ? weekly
                : selectedPeriod == 2 ? monthly
                : selectedPeriod == 3 ? yearly : daily;
        int maxRows = selectedPeriod == 0 ? 7 : (selectedPeriod == 1 ? 8 : (selectedPeriod == 2 ? 6 : 10));

        List<TrendLineChartView.Point> trendPoints = new ArrayList<>();
        List<Map.Entry<String, Long>> entries = new ArrayList<>(activeMap.entrySet());
        int limit = Math.min(maxRows, entries.size());
        for (int i = limit - 1; i >= 0; i--) {
            Map.Entry<String, Long> e = entries.get(i);
            String shortLabel = e.getKey();
            if (selectedPeriod <= 1 && shortLabel.length() == 10) shortLabel = shortLabel.substring(5); // MM-dd
            trendPoints.add(new TrendLineChartView.Point(shortLabel, e.getValue()));
        }
        ((TrendLineChartView) rootView.findViewById(R.id.expense_trend_chart)).setData(trendPoints);
        renderProgressRows(ctx, rootView.findViewById(R.id.period_breakdown_list), activeMap, maxRows);

        // Category donut chart & sorted breakdown
        List<Map.Entry<String, Long>> sortedCats = new ArrayList<>(categories.entrySet());
        sortedCats.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));

        List<CategoryDonutChartView.Slice> slices = new ArrayList<>();
        Map<String, Long> catDisplayMap = new LinkedHashMap<>();
        for (int i = 0; i < sortedCats.size(); i++) {
            Map.Entry<String, Long> e = sortedCats.get(i);
            int color = SLICE_PALETTE[i % SLICE_PALETTE.length];
            slices.add(new CategoryDonutChartView.Slice(e.getKey(), e.getValue(), color));
            int pct = totalExp > 0 ? (int) Math.round((e.getValue() * 100.0) / totalExp) : 0;
            catDisplayMap.put(e.getKey() + " (" + pct + "%)", e.getValue());
        }
        ((CategoryDonutChartView) rootView.findViewById(R.id.category_donut_chart))
                .setData(slices, "Total expenses", Money.displayShort(ctx, totalExp));
        renderProgressRows(ctx, rootView.findViewById(R.id.category_chart), catDisplayMap, Integer.MAX_VALUE);

        // Payment method breakdown
        renderProgressRows(ctx, rootView.findViewById(R.id.payment_chart), payments, Integer.MAX_VALUE);

        // Monthly savings summaries across recorded months
        renderMonthlySummaries(ctx, rootView.findViewById(R.id.monthly_summary_list), all);
    }

    private void renderMonthlySummaries(Context ctx, LinearLayout box, List<Transaction> all) {
        box.removeAllViews();
        TreeMap<String, long[]> byMonth = new TreeMap<>(Collections.reverseOrder());
        for (Transaction t : all) {
            if (t.date.length() < 7) continue;
            String m = t.date.substring(0, 7);
            long[] pair = byMonth.get(m);
            if (pair == null) {
                pair = new long[2];
                byMonth.put(m, pair);
            }
            if ("CREDIT".equals(t.type)) pair[0] += t.amount;
            else pair[1] += t.amount;
        }
        if (byMonth.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText("No monthly records yet.");
            empty.setTextColor(ctx.getColor(R.color.muted));
            box.addView(empty);
            return;
        }
        int count = 0;
        for (Map.Entry<String, long[]> entry : byMonth.entrySet()) {
            if (count++ >= 6) break;
            long inc = entry.getValue()[0];
            long exp = entry.getValue()[1];
            long net = inc - exp;
            TextView row = new TextView(ctx);
            row.setPadding(0, 8, 0, 8);
            row.setTextColor(ctx.getColor(R.color.ink));
            row.setTextSize(13.5f);
            row.setText(entry.getKey()
                    + "   ·   In " + Money.display(ctx, inc)
                    + "   ·   Out " + Money.display(ctx, exp)
                    + "   ·   Net " + (net < 0 ? "−" : "+") + Money.display(ctx, Math.abs(net)));
            box.addView(row);
        }
    }

    private void renderProgressRows(Context ctx, LinearLayout box, Map<String, Long> values, int maxRows) {
        box.removeAllViews();
        if (values.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText("No data recorded yet.");
            empty.setTextColor(ctx.getColor(R.color.muted));
            empty.setPadding(0, 4, 0, 4);
            box.addView(empty);
            return;
        }
        long max = Math.max(1, Collections.max(values.values()));
        int count = 0;
        for (Map.Entry<String, Long> entry : values.entrySet()) {
            if (count++ >= maxRows) break;
            View row = LayoutInflater.from(ctx).inflate(R.layout.item_chart, box, false);
            ((TextView) row.findViewById(R.id.chart_label)).setText(
                    entry.getKey() + "   ·   " + Money.display(ctx, entry.getValue()));
            ((ProgressBar) row.findViewById(R.id.chart_bar)).setProgress(
                    (int) (100.0 * entry.getValue() / max));
            box.addView(row);
        }
    }

    private static long sum(List<Transaction> list, String type, String prefix) {
        long s = 0;
        for (Transaction t : list) {
            if (type.equals(t.type) && (prefix.isEmpty() || t.date.startsWith(prefix))) s += t.amount;
        }
        return s;
    }

    private static void add(Map<String, Long> map, String key, long amount) {
        map.put(key, map.getOrDefault(key, 0L) + amount);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("selectedPeriod", selectedPeriod);
    }
}
