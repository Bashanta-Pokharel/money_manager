package com.example.moneymanager;

import android.app.DatePickerDialog;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import java.util.List;
import java.util.Locale;

public class BudgetFragment extends Fragment implements RefreshablePage {
    private HostNavigator host;
    private View rootView;
    private MaterialButtonToggleGroup sectionToggle;
    private View budgetsSection, goalsSection;
    private boolean showGoalsSection = false;

    private RadioGroup modes, warnings;
    private EditText percentInput, fixedInput;
    private SeekBar percentSlider, amountSlider;
    private boolean syncingInputs = false;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        if (context instanceof HostNavigator) host = (HostNavigator) context;
    }

    public void showGoalsSection() {
        showGoalsSection = true;
        if (sectionToggle != null) {
            sectionToggle.check(R.id.tab_savings_goals);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        rootView = inflater.inflate(R.layout.page_budget, container, false);
        if (savedInstanceState != null) {
            showGoalsSection = savedInstanceState.getBoolean("showGoals", showGoalsSection);
        }

        sectionToggle = rootView.findViewById(R.id.budget_section_toggle);
        budgetsSection = rootView.findViewById(R.id.budgets_section);
        goalsSection = rootView.findViewById(R.id.goals_section);

        modes = rootView.findViewById(R.id.limit_mode);
        warnings = rootView.findViewById(R.id.warning_group);
        percentInput = rootView.findViewById(R.id.percent_input);
        fixedInput = rootView.findViewById(R.id.limit_input);
        percentSlider = rootView.findViewById(R.id.percent_slider);
        amountSlider = rootView.findViewById(R.id.amount_slider);

        sectionToggle.check(showGoalsSection ? R.id.tab_savings_goals : R.id.tab_monthly_budgets);
        applySectionVisibility();
        sectionToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            showGoalsSection = checkedId == R.id.tab_savings_goals;
            applySectionVisibility();
        });

        setupMonthlyLimitControls();

        rootView.findViewById(R.id.new_category_budget).setOnClickListener(v -> promptCategoryBudget(null, 0));
        rootView.findViewById(R.id.new_category).setOnClickListener(v -> promptCustomCategory());
        rootView.findViewById(R.id.new_goal).setOnClickListener(v ->
                openGoalDialog(0, "", 0, 0, Money.date(System.currentTimeMillis())));

        refreshData();
        return rootView;
    }

    private void applySectionVisibility() {
        budgetsSection.setVisibility(showGoalsSection ? View.GONE : View.VISIBLE);
        goalsSection.setVisibility(showGoalsSection ? View.VISIBLE : View.GONE);
    }

    private void setupMonthlyLimitControls() {
        Context ctx = requireContext();
        String mode = UserPreferences.budgetMode(ctx);
        syncingInputs = true;
        modes.check("percent".equals(mode) ? R.id.mode_percent : R.id.mode_fixed);
        percentInput.setText(String.valueOf(UserPreferences.budgetPercent(ctx)));
        long limit = UserPreferences.budgetLimit(ctx);
        fixedInput.setText(limit > 0 ? String.format(Locale.US, "%d.%02d", limit / 100, limit % 100) : "10000");
        int warning = UserPreferences.budgetWarning(ctx);
        warnings.check(warning == 90 ? R.id.warn_90 : warning == 100 ? R.id.warn_100 : R.id.warn_80);
        syncingInputs = false;

        percentSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) percentInput.setText(String.valueOf(progress + 1));
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        amountSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) fixedInput.setText(String.valueOf((progress + 1) * 1000));
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        modes.setOnCheckedChangeListener((g, id) -> updatePreview());
        warnings.setOnCheckedChangeListener((g, id) -> updatePreview());
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!syncingInputs) updatePreview();
            }
            public void afterTextChanged(Editable s) {}
        };
        percentInput.addTextChangedListener(watcher);
        fixedInput.addTextChangedListener(watcher);

        rootView.findViewById(R.id.preset_80).setOnClickListener(v -> percentInput.setText("80"));
        rootView.findViewById(R.id.preset_90).setOnClickListener(v -> percentInput.setText("90"));
        rootView.findViewById(R.id.preset_5000).setOnClickListener(v -> fixedInput.setText("5000"));
        rootView.findViewById(R.id.preset_10000).setOnClickListener(v -> fixedInput.setText("10000"));

        rootView.findViewById(R.id.save_limit).setOnClickListener(v -> {
            boolean byPercent = modes.getCheckedRadioButtonId() == R.id.mode_percent;
            try {
                int alertPct = selectedWarningPoint();
                int pct = byPercent ? MonthlyBudget.parsePercent(percentInput.getText().toString().trim())
                        : UserPreferences.budgetPercent(requireContext());
                long fixedVal = !byPercent ? Money.parse(fixedInput.getText().toString().trim())
                        : UserPreferences.budgetLimit(requireContext());

                UserPreferences.saveBudget(requireContext(), byPercent ? "percent" : "fixed", pct, fixedVal, alertPct);
                InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(fixedInput.getWindowToken(), 0);
                if (host != null) {
                    host.requestNotificationPermissionIfNeeded();
                    BudgetNotificationHelper.evaluateAndNotify(requireContext(), host.db());
                    host.refreshAllPages();
                }
                Toast.makeText(requireContext(), "Monthly budget saved", Toast.LENGTH_SHORT).show();
            } catch (IllegalArgumentException e) {
                (byPercent ? percentInput : fixedInput).setError(e.getMessage());
            }
        });

        rootView.findViewById(R.id.clear_limit).setOnClickListener(v -> {
            UserPreferences.turnOffBudget(requireContext());
            if (host != null) host.refreshAllPages();
            Toast.makeText(requireContext(), "Monthly limit turned off", Toast.LENGTH_SHORT).show();
        });
    }

    private int selectedWarningPoint() {
        int id = warnings.getCheckedRadioButtonId();
        return id == R.id.warn_90 ? 90 : id == R.id.warn_100 ? 100 : 80;
    }

    private void updatePreview() {
        if (rootView == null || host == null || !isAdded()) return;
        Context ctx = requireContext();
        boolean byPercent = modes.getCheckedRadioButtonId() == R.id.mode_percent;
        rootView.findViewById(R.id.percent_options).setVisibility(byPercent ? View.VISIBLE : View.GONE);
        rootView.findViewById(R.id.fixed_options).setVisibility(byPercent ? View.GONE : View.VISIBLE);

        try {
            percentSlider.setProgress(MonthlyBudget.parsePercent(percentInput.getText().toString().trim()) - 1);
        } catch (IllegalArgumentException ignored) {}
        try {
            long val = Money.parse(fixedInput.getText().toString().trim());
            amountSlider.setProgress((int) Math.max(0, Math.min(99, val / 100000 - 1)));
        } catch (IllegalArgumentException ignored) {}

        String month = Money.date(System.currentTimeMillis()).substring(0, 7);
        long income = 0, spent = 0;
        for (Transaction t : host.db().all()) {
            if (!t.date.startsWith(month)) continue;
            if ("CREDIT".equals(t.type)) income += t.amount;
            else if ("DEBIT".equals(t.type)) spent += t.amount;
        }

        StringBuilder msg = new StringBuilder();
        msg.append("Month income: ").append(Money.display(ctx, income))
                .append("  ·  Spent: ").append(Money.display(ctx, spent));
        try {
            long cap = byPercent
                    ? MonthlyBudget.percentageLimit(income, MonthlyBudget.parsePercent(percentInput.getText().toString().trim()))
                    : Money.parse(fixedInput.getText().toString().trim());
            int alert = selectedWarningPoint();
            msg.append("\nTarget limit: ").append(Money.display(ctx, cap));
            if (byPercent && income == 0) {
                msg.append("\nAdd income this month to compute limit.");
            } else {
                msg.append("\nAlert triggers at ").append(alert).append("% (")
                        .append(Money.display(ctx, MonthlyBudget.percentageLimit(cap, alert))).append(")");
            }
        } catch (IllegalArgumentException e) {
            msg.append("\nEnter a valid limit to preview.");
        }
        ((TextView) rootView.findViewById(R.id.budget_preview)).setText(msg.toString());
    }

    @Override
    public void refreshData() {
        if (rootView == null || host == null || !isAdded()) return;
        Context ctx = requireContext();
        MoneyDatabase db = host.db();
        List<Transaction> all = db.all();
        String month = Money.date(System.currentTimeMillis()).substring(0, 7);

        long monthIncome = 0, monthSpent = 0;
        for (Transaction t : all) {
            if (!t.date.startsWith(month)) continue;
            if ("CREDIT".equals(t.type)) monthIncome += t.amount;
            else if ("DEBIT".equals(t.type)) monthSpent += t.amount;
        }

        String mode = UserPreferences.budgetMode(ctx);
        long limit = "percent".equals(mode)
                ? MonthlyBudget.percentageLimit(monthIncome, UserPreferences.budgetPercent(ctx))
                : ("fixed".equals(mode) ? UserPreferences.budgetLimit(ctx) : 0);
        int warning = UserPreferences.budgetWarning(ctx);

        TextView alertBanner = rootView.findViewById(R.id.budget_alert_banner);
        TextView summaryText = rootView.findViewById(R.id.budget_summary_text);
        LinearProgressIndicator summaryBar = rootView.findViewById(R.id.budget_summary_bar);

        if ("off".equals(mode) || limit <= 0) {
            alertBanner.setVisibility(View.GONE);
            summaryBar.setVisibility(View.GONE);
            summaryText.setText("Month spent: " + Money.display(ctx, monthSpent)
                    + ("percent".equals(mode) ? "\nWaiting for monthly income to compute limit." : "\nNo monthly limit is currently active."));
        } else {
            int pct = MonthlyBudget.progress(monthSpent, limit);
            long remaining = Math.max(0, limit - monthSpent);
            summaryBar.setVisibility(View.VISIBLE);
            summaryBar.setProgress(pct);
            boolean over = monthSpent > limit;
            boolean warn = pct >= warning;
            int color = ctx.getColor(over ? R.color.debit : (warn ? R.color.warning : R.color.credit));
            summaryBar.setIndicatorColor(color);
            summaryText.setText("Spent " + Money.display(ctx, monthSpent) + " of " + Money.display(ctx, limit)
                    + "\n" + (over ? "Exceeded by " + Money.display(ctx, monthSpent - limit)
                    : "Remaining: " + Money.display(ctx, remaining)) + " (" + pct + "% used)");

            if (over) {
                alertBanner.setVisibility(View.VISIBLE);
                alertBanner.setBackgroundResource(R.drawable.pill_debit_bg);
                alertBanner.setTextColor(ctx.getColor(R.color.debit));
                alertBanner.setText("Alert: Monthly budget exceeded by " + Money.display(ctx, monthSpent - limit) + "!");
            } else if (warn) {
                alertBanner.setVisibility(View.VISIBLE);
                alertBanner.setBackgroundResource(R.drawable.pill_warning_bg);
                alertBanner.setTextColor(ctx.getColor(R.color.warning));
                alertBanner.setText("Heads up: You have reached " + pct + "% of your monthly budget.");
            } else {
                alertBanner.setVisibility(View.GONE);
            }
        }

        updatePreview();
        renderCategoryBudgets(ctx, db, all, month);
        renderCustomCategories(ctx, db);
        renderGoals(ctx, db);
    }

    private void renderCategoryBudgets(Context ctx, MoneyDatabase db, List<Transaction> all, String month) {
        LinearLayout container = rootView.findViewById(R.id.category_budgets);
        container.removeAllViews();
        List<CategoryBudget> list = db.allCategoryBudgets();
        if (list.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText("No category budgets yet. Tap \"+ Add budget\" to limit spending per category.");
            empty.setTextColor(ctx.getColor(R.color.muted));
            empty.setPadding(4, 6, 4, 8);
            container.addView(empty);
            return;
        }
        for (CategoryBudget cb : list) {
            long spent = 0;
            for (Transaction t : all) {
                if ("DEBIT".equals(t.type) && cb.category.equals(t.category) && t.date.startsWith(month)) {
                    spent += t.amount;
                }
            }
            int pct = MonthlyBudget.progress(spent, cb.amount);
            boolean over = spent > cb.amount;
            boolean warn = pct >= 80;

            View row = LayoutInflater.from(ctx).inflate(R.layout.item_budget_row, container, false);
            ((TextView) row.findViewById(R.id.row_title)).setText(cb.category);

            TextView badge = row.findViewById(R.id.row_badge);
            badge.setText(over ? "Exceeded" : (warn ? pct + "% Warning" : pct + "% used"));
            badge.setBackgroundResource(over ? R.drawable.pill_debit_bg : (warn ? R.drawable.pill_warning_bg : R.drawable.pill_credit_bg));
            int color = ctx.getColor(over ? R.color.debit : (warn ? R.color.warning : R.color.credit));
            badge.setTextColor(color);

            long rem = Math.max(0, cb.amount - spent);
            ((TextView) row.findViewById(R.id.row_subtitle)).setText(
                    "Spent " + Money.display(ctx, spent) + " of " + Money.display(ctx, cb.amount)
                            + " · " + (over ? "Over by " + Money.display(ctx, spent - cb.amount) : "Left " + Money.display(ctx, rem)));

            LinearProgressIndicator bar = row.findViewById(R.id.row_progress);
            bar.setProgress(pct);
            bar.setIndicatorColor(color);

            MaterialButton editBtn = row.findViewById(R.id.row_primary_action);
            editBtn.setText("Edit limit");
            editBtn.setOnClickListener(v -> promptCategoryBudget(cb.category, cb.amount));

            MaterialButton deleteBtn = row.findViewById(R.id.row_secondary_action);
            deleteBtn.setText("Remove");
            deleteBtn.setOnClickListener(v -> new AlertDialog.Builder(ctx)
                    .setTitle("Remove category budget?")
                    .setMessage("Remove monthly budget for " + cb.category + "?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Remove", (d, w) -> {
                        db.deleteCategoryBudget(cb.category);
                        if (host != null) host.refreshAllPages();
                    })
                    .show());

            container.addView(row);
        }
    }

    private void renderCustomCategories(Context ctx, MoneyDatabase db) {
        LinearLayout box = rootView.findViewById(R.id.custom_categories_list);
        box.removeAllViews();
        List<String> inc = db.customCategories("CREDIT");
        List<String> exp = db.customCategories("DEBIT");
        if (inc.isEmpty() && exp.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText("No custom categories added yet.");
            empty.setTextColor(ctx.getColor(R.color.muted));
            empty.setPadding(4, 4, 4, 8);
            box.addView(empty);
            return;
        }
        addCustomCategoryRows(ctx, db, box, "CREDIT", "Income", inc);
        addCustomCategoryRows(ctx, db, box, "DEBIT", "Expense", exp);
    }

    private void addCustomCategoryRows(Context ctx, MoneyDatabase db, LinearLayout box, String type, String label, List<String> names) {
        for (String name : names) {
            View card = LayoutInflater.from(ctx).inflate(R.layout.item_budget_row, box, false);
            ((TextView) card.findViewById(R.id.row_title)).setText(name);
            TextView badge = card.findViewById(R.id.row_badge);
            badge.setText(label);
            badge.setBackgroundResource("CREDIT".equals(type) ? R.drawable.pill_credit_bg : R.drawable.pill_debit_bg);
            badge.setTextColor(ctx.getColor("CREDIT".equals(type) ? R.color.credit : R.color.debit));
            card.findViewById(R.id.row_subtitle).setVisibility(View.GONE);
            card.findViewById(R.id.row_progress).setVisibility(View.GONE);
            card.findViewById(R.id.row_primary_action).setVisibility(View.GONE);
            MaterialButton remove = card.findViewById(R.id.row_secondary_action);
            remove.setText("Delete");
            remove.setOnClickListener(v -> new AlertDialog.Builder(ctx)
                    .setTitle("Delete category?")
                    .setMessage("Remove custom category \"" + name + "\"? Existing transactions will remain.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete", (d, w) -> {
                        db.deleteCustomCategory(type, name);
                        if (host != null) host.refreshAllPages();
                    })
                    .show());
            box.addView(card);
        }
    }

    private void renderGoals(Context ctx, MoneyDatabase db) {
        LinearLayout list = rootView.findViewById(R.id.goals_list);
        list.removeAllViews();
        List<SavingsGoal> goals = db.allGoals();
        if (goals.isEmpty()) {
            TextView empty = new TextView(ctx);
            empty.setText("No savings goals yet. Tap \"Create savings goal\" to start saving toward a target.");
            empty.setTextColor(ctx.getColor(R.color.muted));
            empty.setPadding(6, 12, 6, 12);
            list.addView(empty);
            return;
        }
        for (SavingsGoal g : goals) {
            int pct = MonthlyBudget.progress(g.saved, g.target);
            boolean reached = g.saved >= g.target;

            View row = LayoutInflater.from(ctx).inflate(R.layout.item_budget_row, list, false);
            ((TextView) row.findViewById(R.id.row_title)).setText(g.name);

            TextView badge = row.findViewById(R.id.row_badge);
            badge.setText(reached ? "Completed!" : pct + "%");
            badge.setBackgroundResource(reached ? R.drawable.pill_credit_bg : R.drawable.pill_brand_bg);
            badge.setTextColor(ctx.getColor(reached ? R.color.credit : R.color.brand));

            long remaining = Math.max(0, g.target - g.saved);
            ((TextView) row.findViewById(R.id.row_subtitle)).setText(
                    "Saved " + Money.display(ctx, g.saved) + " / " + Money.display(ctx, g.target)
                            + "\n" + (reached ? "Target reached!" : "Remaining: " + Money.display(ctx, remaining))
                            + " · Target date: " + g.targetDate);

            LinearProgressIndicator bar = row.findViewById(R.id.row_progress);
            bar.setProgress(pct);
            bar.setIndicatorColor(ctx.getColor(reached ? R.color.credit : R.color.accent));

            MaterialButton addBtn = row.findViewById(R.id.row_primary_action);
            addBtn.setText("+ Add savings");
            addBtn.setOnClickListener(v -> promptAddSavings(g));

            MaterialButton editDel = row.findViewById(R.id.row_secondary_action);
            editDel.setText("Edit / Delete");
            editDel.setTextColor(ctx.getColor(R.color.muted));
            editDel.setOnClickListener(v -> new AlertDialog.Builder(ctx)
                    .setTitle(g.name)
                    .setItems(new String[]{"Edit goal", "Delete goal"}, (d, which) -> {
                        if (which == 0) {
                            openGoalDialog(g.id, g.name, g.target, g.saved, g.targetDate);
                        } else {
                            new AlertDialog.Builder(ctx)
                                    .setTitle("Delete savings goal?")
                                    .setMessage("Remove \"" + g.name + "\" permanently?")
                                    .setNegativeButton("Cancel", null)
                                    .setPositiveButton("Delete", (d2, w2) -> {
                                        db.deleteGoal(g.id);
                                        if (host != null) host.refreshAllPages();
                                    })
                                    .show();
                        }
                    })
                    .show());

            list.addView(row);
        }
    }

    private void promptAddSavings(SavingsGoal goal) {
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint("Amount to add (" + Money.currencyCode(requireContext()) + ")");
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("Add to \"" + goal.name + "\"")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                long delta = Money.parse(input.getText().toString().trim());
                host.db().addSavingsToGoal(goal.id, delta);
                dialog.dismiss();
                host.refreshAllPages();
                Toast.makeText(requireContext(), "Savings updated!", Toast.LENGTH_SHORT).show();
            } catch (IllegalArgumentException e) {
                input.setError(e.getMessage());
            }
        }));
        dialog.show();
    }

    private void openGoalDialog(long id, String name, long target, long saved, String initialDate) {
        View form = getLayoutInflater().inflate(R.layout.dialog_goal, null);
        EditText n = form.findViewById(R.id.goal_name);
        EditText t = form.findViewById(R.id.goal_target);
        EditText s = form.findViewById(R.id.goal_saved);
        MaterialButton dateBtn = form.findViewById(R.id.goal_date);
        String[] selected = {initialDate};

        n.setText(name);
        if (target > 0) t.setText(String.format(Locale.US, "%d.%02d", target / 100, target % 100));
        s.setText(String.format(Locale.US, "%d.%02d", saved / 100, saved % 100));
        dateBtn.setText(initialDate);
        dateBtn.setOnClickListener(v -> {
            String[] parts = selected[0].split("-");
            new DatePickerDialog(requireContext(), (picker, y, m, d) -> {
                selected[0] = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
                dateBtn.setText(selected[0]);
            }, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1, Integer.parseInt(parts[2])).show();
        });

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(id == 0 ? "Create savings goal" : "Edit savings goal")
                .setView(form)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                String goalName = n.getText().toString().trim();
                if (goalName.isEmpty()) {
                    n.setError("Enter a goal name.");
                    return;
                }
                long targetAmt = Money.parse(t.getText().toString().trim());
                String rawSaved = s.getText().toString().trim();
                long savedAmt = (rawSaved.isEmpty() || rawSaved.equals("0") || rawSaved.equals("0.00"))
                        ? 0 : Money.parse(rawSaved);
                host.db().saveGoal(id, goalName, targetAmt, savedAmt, selected[0]);
                dialog.dismiss();
                host.refreshAllPages();
            } catch (IllegalArgumentException e) {
                t.setError(e.getMessage());
            }
        }));
        dialog.show();
    }

    private void promptCategoryBudget(String fixedCategory, long existingAmount) {
        if (fixedCategory != null) {
            showCategoryAmountDialog(fixedCategory, existingAmount);
            return;
        }
        List<String> categories = host.db().categories("DEBIT");
        new AlertDialog.Builder(requireContext())
                .setTitle("Select expense category")
                .setItems(categories.toArray(new String[0]), (d, i) -> showCategoryAmountDialog(categories.get(i), 0))
                .show();
    }

    private void showCategoryAmountDialog(String category, long existingAmount) {
        EditText amount = new EditText(requireContext());
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setHint("Monthly limit (" + Money.currencyCode(requireContext()) + ")");
        if (existingAmount > 0) {
            amount.setText(String.format(Locale.US, "%d.%02d", existingAmount / 100, existingAmount % 100));
        }
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(category + " budget")
                .setView(amount)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                host.db().categoryBudget(category, Money.parse(amount.getText().toString().trim()));
                dialog.dismiss();
                if (host != null) {
                    host.requestNotificationPermissionIfNeeded();
                    BudgetNotificationHelper.evaluateAndNotify(requireContext(), host.db());
                    host.refreshAllPages();
                }
            } catch (IllegalArgumentException e) {
                amount.setError(e.getMessage());
            }
        }));
        dialog.show();
    }

    private void promptCustomCategory() {
        new AlertDialog.Builder(requireContext())
                .setTitle("Category type")
                .setItems(new String[]{"Income category", "Expense category"}, (d, i) -> {
                    EditText name = new EditText(requireContext());
                    name.setHint("Category name");
                    name.setSingleLine(true);
                    new AlertDialog.Builder(requireContext())
                            .setTitle("Add custom category")
                            .setView(name)
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Save", (x, w) -> {
                                String value = name.getText().toString().trim();
                                if (!value.isEmpty()) {
                                    host.db().addCategory(i == 0 ? "CREDIT" : "DEBIT", value);
                                    if (host != null) host.refreshAllPages();
                                    Toast.makeText(requireContext(), "Category saved", Toast.LENGTH_SHORT).show();
                                }
                            })
                            .show();
                })
                .show();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("showGoals", showGoalsSection);
    }
}
