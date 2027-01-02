package com.example.moneymanager;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import java.util.List;
import java.util.Locale;

public class FinanceToolsActivity extends BaseActivity {
    private MoneyDatabase db;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!SessionManager.hasActiveSession(this)) {
            finish();
            return;
        }
        db = new MoneyDatabase(this);
        setContentView(R.layout.activity_finance_tools);
        fitSystemBars();
        findViewById(R.id.tools_back).setOnClickListener(v -> finish());
        findViewById(R.id.new_goal).setOnClickListener(v -> goal(0, "", 0, 0, Money.date(System.currentTimeMillis())));
        findViewById(R.id.new_category_budget).setOnClickListener(v -> categoryBudget());
        findViewById(R.id.new_category).setOnClickListener(v -> category());
        refresh();
    }

    private void refresh() {
        LinearLayout list = findViewById(R.id.goals_list);
        list.removeAllViews();
        for (SavingsGoal g : db.allGoals()) {
            View row = getLayoutInflater().inflate(R.layout.item_chart, list, false);
            ((TextView) row.findViewById(R.id.chart_label)).setText(
                    g.name + " · " + Money.display(this, g.saved) + " / " + Money.display(this, g.target) + "\nTarget " + g.targetDate);
            ((ProgressBar) row.findViewById(R.id.chart_bar)).setProgress(MonthlyBudget.progress(g.saved, g.target));
            row.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(g.name)
                    .setItems(new String[]{"Edit progress", "Delete goal"}, (d, which) -> {
                        if (which == 0) goal(g.id, g.name, g.target, g.saved, g.targetDate);
                        else new AlertDialog.Builder(this).setMessage("Delete this goal?").setNegativeButton("Cancel", null)
                                .setPositiveButton("Delete", (dialog, w) -> {
                                    db.deleteGoal(g.id);
                                    refresh();
                                }).show();
                    }).show());
            list.addView(row);
        }
        if (list.getChildCount() == 0) {
            TextView empty = new TextView(this);
            empty.setText("Create a goal to track your savings.");
            list.addView(empty);
        }

        LinearLayout budgets = findViewById(R.id.category_budgets);
        budgets.removeAllViews();
        String month = Money.date(System.currentTimeMillis()).substring(0, 7);
        List<Transaction> all = db.all();
        for (CategoryBudget cb : db.allCategoryBudgets()) {
            long spent = 0;
            for (Transaction t : all) {
                if ("DEBIT".equals(t.type) && cb.category.equals(t.category) && t.date.startsWith(month)) {
                    spent += t.amount;
                }
            }
            View row = getLayoutInflater().inflate(R.layout.item_chart, budgets, false);
            ((TextView) row.findViewById(R.id.chart_label)).setText(
                    cb.category + " · " + Money.display(this, spent) + " / " + Money.display(this, cb.amount));
            ((ProgressBar) row.findViewById(R.id.chart_bar)).setProgress(MonthlyBudget.progress(spent, cb.amount));
            row.setOnClickListener(v -> categoryBudget());
            budgets.addView(row);
        }
    }

    private void goal(long id, String name, long target, long saved, String initialDate) {
        View form = getLayoutInflater().inflate(R.layout.dialog_goal, null);
        EditText n = form.findViewById(R.id.goal_name);
        EditText t = form.findViewById(R.id.goal_target);
        EditText s = form.findViewById(R.id.goal_saved);
        View date = form.findViewById(R.id.goal_date);
        String[] selected = {initialDate};
        n.setText(name);
        if (target > 0) t.setText(String.format(Locale.US, "%d.%02d", target / 100, target % 100));
        s.setText(String.format(Locale.US, "%d.%02d", saved / 100, saved % 100));
        if (date instanceof android.widget.TextView) ((android.widget.TextView) date).setText(initialDate);
        date.setOnClickListener(v -> {
            String[] parts = selected[0].split("-");
            new DatePickerDialog(this, (picker, y, m, d) -> {
                selected[0] = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
                if (date instanceof android.widget.TextView) ((android.widget.TextView) date).setText(selected[0]);
            }, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1, Integer.parseInt(parts[2])).show();
        });
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(id == 0 ? "Create goal" : "Edit goal")
                .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(-1).setOnClickListener(v -> {
            try {
                long amount = Money.parse(t.getText().toString().trim());
                String raw = s.getText().toString().trim();
                long progress = raw.equals("0") || raw.equals("0.00") || raw.isEmpty() ? 0 : Money.parse(raw);
                db.saveGoal(id, n.getText().toString(), amount, progress, selected[0]);
                dialog.dismiss();
                refresh();
            } catch (IllegalArgumentException e) {
                n.setError(e.getMessage());
            }
        }));
        dialog.show();
    }

    private void categoryBudget() {
        List<String> categories = db.categories("DEBIT");
        new AlertDialog.Builder(this).setTitle("Expense category").setItems(categories.toArray(new String[0]), (d, i) -> {
            EditText amount = new EditText(this);
            amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            amount.setHint("Monthly limit");
            AlertDialog dialog = new AlertDialog.Builder(this).setTitle(categories.get(i)).setView(amount)
                    .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
            dialog.setOnShowListener(x -> dialog.getButton(-1).setOnClickListener(v -> {
                try {
                    db.categoryBudget(categories.get(i), Money.parse(amount.getText().toString().trim()));
                    dialog.dismiss();
                    refresh();
                } catch (IllegalArgumentException e) {
                    amount.setError(e.getMessage());
                }
            }));
            dialog.show();
        }).show();
    }

    private void category() {
        new AlertDialog.Builder(this).setTitle("Category type").setItems(new String[]{"Income", "Expense"}, (d, i) -> {
            EditText name = new EditText(this);
            name.setHint("Category name");
            new AlertDialog.Builder(this).setTitle("Add category").setView(name).setNegativeButton("Cancel", null)
                    .setPositiveButton("Save", (x, w) -> {
                        String value = name.getText().toString().trim();
                        if (!value.isEmpty()) {
                            db.addCategory(i == 0 ? "CREDIT" : "DEBIT", value);
                            Toast.makeText(this, "Category saved", Toast.LENGTH_SHORT).show();
                        }
                    }).show();
        }).show();
    }

    @Override
    protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }
}
