package com.example.moneymanager;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DashboardFragment extends Fragment implements RefreshablePage {
    private HostNavigator host;
    private TransactionAdapter recentAdapter;
    private View rootView;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof HostNavigator) host = (HostNavigator) context;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        rootView = inflater.inflate(R.layout.page_dashboard, container, false);
        recentAdapter = new TransactionAdapter(requireContext(), t -> {
            if (host != null) host.openTransactionDetails(t);
        });

        rootView.findViewById(R.id.home_avatar).setOnClickListener(v -> { if (host != null) host.openTab(4); });
        rootView.findViewById(R.id.add_money).setOnClickListener(v -> { if (host != null) host.openEntry("CREDIT", 0); });
        rootView.findViewById(R.id.spend_money).setOnClickListener(v -> { if (host != null) host.openEntry("DEBIT", 0); });
        rootView.findViewById(R.id.finance_tools).setOnClickListener(v -> { if (host != null) host.openBudgetGoals(); });
        rootView.findViewById(R.id.quick_analytics).setOnClickListener(v -> { if (host != null) host.openTab(3); });
        rootView.findViewById(R.id.manage_budget).setOnClickListener(v -> { if (host != null) host.openTab(2); });
        rootView.findViewById(R.id.view_all).setOnClickListener(v -> { if (host != null) host.openTab(1); });

        refreshData();
        return rootView;
    }

    @Override
    public void refreshData() {
        if (rootView == null || host == null || !isAdded()) return;
        Context ctx = requireContext();
        MoneyDatabase db = host.db();

        ImageView avatar = rootView.findViewById(R.id.home_avatar);
        ProfilePhoto.show(ctx, avatar);

        String name = SessionManager.getCurrentUserName(ctx);
        boolean isGuest = SessionManager.isGuest(ctx);
        ((TextView) rootView.findViewById(R.id.profile_greeting)).setText(
                isGuest && ("Guest".equalsIgnoreCase(name) || name.isEmpty())
                        ? "Guest Ledger"
                        : (name.isEmpty() ? "Welcome back" : "Hello, " + name));
        ((TextView) rootView.findViewById(R.id.home_sub_greeting)).setText(
                "Currency: " + Money.currencyCode(ctx) + (isGuest ? " · Local Guest Mode" : " · Personal Finance Dashboard"));

        List<Transaction> all = db.all();
        long allCredit = sum(all, "CREDIT", "");
        long allDebit = sum(all, "DEBIT", "");

        String today = Money.date(System.currentTimeMillis());
        String month = today.substring(0, 7);
        long monthIncome = sum(all, "CREDIT", month);
        long monthSpent = sum(all, "DEBIT", month);
        long todaySpent = sum(all, "DEBIT", today);
        long monthSavings = monthIncome - monthSpent;

        ((TextView) rootView.findViewById(R.id.balance)).setText(Money.display(ctx, db.balance()));
        ((TextView) rootView.findViewById(R.id.month_savings)).setText(
                "Month savings: " + (monthSavings < 0 ? "−" : "+") + Money.display(ctx, Math.abs(monthSavings)));
        ((TextView) rootView.findViewById(R.id.overview_credit)).setText(Money.display(ctx, allCredit));
        ((TextView) rootView.findViewById(R.id.overview_debit)).setText(Money.display(ctx, allDebit));
        ((TextView) rootView.findViewById(R.id.month_income_sub)).setText("This month: " + Money.display(ctx, monthIncome));
        ((TextView) rootView.findViewById(R.id.month_expense_sub)).setText("This month: " + Money.display(ctx, monthSpent));

        String topCategory = topExpenseCategory(all, month);
        int monthCount = 0;
        for (Transaction t : all) if (t.date.startsWith(month)) monthCount++;
        ((TextView) rootView.findViewById(R.id.overview_text)).setText(
                "This month's entries: " + monthCount + "  (Total: " + all.size() + ")\n"
                        + "Today spent: " + Money.display(ctx, todaySpent) + "\n"
                        + "Top spending category: " + topCategory);

        // Monthly Budget Progress
        String mode = UserPreferences.budgetMode(ctx);
        long limit = "percent".equals(mode)
                ? MonthlyBudget.percentageLimit(monthIncome, UserPreferences.budgetPercent(ctx))
                : ("fixed".equals(mode) ? UserPreferences.budgetLimit(ctx) : 0);
        String basis = "percent".equals(mode)
                ? UserPreferences.budgetPercent(ctx) + "% of monthly income"
                : "Fixed monthly limit";

        TextView statusView = rootView.findViewById(R.id.budget_status);
        TextView limitInfo = rootView.findViewById(R.id.limit_warning);
        LinearProgressIndicator progress = rootView.findViewById(R.id.budget_progress);
        MaterialButton manageBtn = rootView.findViewById(R.id.manage_budget);

        if ("off".equals(mode)) {
            statusView.setText("Not set");
            statusView.setBackgroundResource(R.drawable.pill_brand_bg);
            statusView.setTextColor(ctx.getColor(R.color.brand));
            limitInfo.setText("Set a monthly spending limit to track remaining budget and get 80% alerts.");
            progress.setVisibility(View.GONE);
            manageBtn.setText("Set monthly limit");
        } else if (limit == 0 && "percent".equals(mode)) {
            statusView.setText("Waiting");
            statusView.setBackgroundResource(R.drawable.pill_brand_bg);
            statusView.setTextColor(ctx.getColor(R.color.brand));
            limitInfo.setText(basis + "\nAdd income to compute this month's cap. Spent: " + Money.display(ctx, monthSpent));
            progress.setVisibility(View.GONE);
            manageBtn.setText("Edit monthly limit");
        } else {
            int warning = UserPreferences.budgetWarning(ctx);
            int pct = MonthlyBudget.progress(monthSpent, limit);
            String status = MonthlyBudget.status(monthSpent, limit, warning);
            statusView.setText(status + " · " + pct + "%");

            boolean over = monthSpent > limit;
            boolean warn = pct >= warning;
            statusView.setBackgroundResource(over ? R.drawable.pill_debit_bg : (warn ? R.drawable.pill_warning_bg : R.drawable.pill_credit_bg));
            int badgeColor = ctx.getColor(over ? R.color.debit : (warn ? R.color.warning : R.color.credit));
            statusView.setTextColor(badgeColor);
            progress.setIndicatorColor(badgeColor);
            progress.setVisibility(View.VISIBLE);
            progress.setProgress(pct);

            long remaining = Math.max(0, limit - monthSpent);
            String extra = over
                    ? "Exceeded by " + Money.display(ctx, monthSpent - limit)
                    : "Remaining " + Money.display(ctx, remaining);
            limitInfo.setText(basis + "\nSpent " + Money.display(ctx, monthSpent) + " of " + Money.display(ctx, limit)
                    + "\n" + extra + " · Alert at " + warning + "%");
            manageBtn.setText("Edit monthly limit");
        }

        // Income vs Expense Bar Chart (last 6 months)
        IncomeExpenseChartView chart = rootView.findViewById(R.id.dashboard_chart);
        chart.setData(buildMonthlyComparison(all, 6));

        // Recent transactions
        LinearLayout recentList = rootView.findViewById(R.id.recent_list);
        recentAdapter.render(recentList, all.subList(0, Math.min(5, all.size())));
    }

    private static long sum(List<Transaction> list, String type, String prefix) {
        long s = 0;
        for (Transaction t : list) {
            if (type.equals(t.type) && (prefix.isEmpty() || t.date.startsWith(prefix))) {
                s += t.amount;
            }
        }
        return s;
    }

    private static String topExpenseCategory(List<Transaction> list, String month) {
        Map<String, Long> totals = new LinkedHashMap<>();
        for (Transaction t : list) {
            if ("DEBIT".equals(t.type) && t.date.startsWith(month)) {
                totals.put(t.category, totals.getOrDefault(t.category, 0L) + t.amount);
            }
        }
        if (totals.isEmpty()) return "None yet";
        return Collections.max(totals.entrySet(), Map.Entry.comparingByValue()).getKey();
    }

    static List<IncomeExpenseChartView.BarEntry> buildMonthlyComparison(List<Transaction> all, int monthsCount) {
        List<IncomeExpenseChartView.BarEntry> result = new ArrayList<>();
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyy-MM", Locale.US);
        SimpleDateFormat labelFmt = new SimpleDateFormat("MMM", Locale.US);
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.DAY_OF_MONTH, 1);
        cal.add(Calendar.MONTH, -(monthsCount - 1));
        for (int i = 0; i < monthsCount; i++) {
            String key = keyFmt.format(cal.getTime());
            String label = labelFmt.format(cal.getTime());
            long inc = sum(all, "CREDIT", key);
            long exp = sum(all, "DEBIT", key);
            result.add(new IncomeExpenseChartView.BarEntry(label, inc, exp));
            cal.add(Calendar.MONTH, 1);
        }
        return result;
    }
}
