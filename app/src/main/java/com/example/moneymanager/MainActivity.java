package com.example.moneymanager;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.ImageView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public class MainActivity extends BaseActivity {
    private MoneyDatabase db;
    private SharedPreferences settings;
    private LinearLayout content;
    private TransactionAdapter adapter;
    private int page;
    private final ActivityResultLauncher<String> photoPicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;
                try {
                    ProfilePhoto.save(this, uri);
                    if (page == 3) ProfilePhoto.show(this, findViewById(R.id.settings_avatar));
                    Toast.makeText(this, "Profile photo saved", Toast.LENGTH_SHORT).show();
                } catch (java.io.IOException | RuntimeException e) {
                    Toast.makeText(this, "Could not save this photo", Toast.LENGTH_SHORT).show();
                }
            });
    private String search = "", filterType = "All types", filterCategory = "All categories", filterDate = "";
    private final int[] navIds = {R.id.nav_home, R.id.nav_history, R.id.nav_reports, R.id.nav_settings};
    private final String[] titles = {"Money Manager", "Transaction history", "Reports & statistics", "Settings"};

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        db = new MoneyDatabase(this);
        settings = getSharedPreferences("settings", MODE_PRIVATE);
        adapter = new TransactionAdapter(this, this::details);
        setContentView(R.layout.activity_main);
        fitSystemBars();
        content = findViewById(R.id.page_content);
        if (state != null) {
            page = state.getInt("page");
            search = state.getString("search", "");
            filterType = state.getString("type", "All types");
            filterCategory = state.getString("category", "All categories");
            filterDate = state.getString("date", "");
        }
        findViewById(R.id.toggle_amounts).setOnClickListener(v -> {
            settings.edit().putBoolean("amounts_hidden", !Money.hidden(this)).apply();
            showPage();
        });
        for (int i = 0; i < navIds.length; i++) {
            final int index = i;
            findViewById(navIds[i]).setOnClickListener(v -> { page = index; showPage(); });
        }
    }
    @Override protected void onResume() { super.onResume(); showPage(); }
    private void showPage() {
        content.removeAllViews();
        if (content.getParent() instanceof android.view.View) {
            ((View)content.getParent()).scrollTo(0, 0);
        }
        com.google.android.material.button.MaterialButton toggle = findViewById(R.id.toggle_amounts);
        boolean hidden = Money.hidden(this);
        toggle.setVisibility(page == 3 ? View.GONE : View.VISIBLE);
        toggle.setText(hidden ? "Show" : "Hide");
        toggle.setIconResource(hidden ? R.drawable.ic_hidden : R.drawable.ic_visible);
        toggle.setContentDescription(hidden ? "Show monetary amounts" : "Hide monetary amounts");
        ((TextView)findViewById(R.id.page_title)).setText(titles[page]);
        for (int i = 0; i < navIds.length; i++) {
            View nav = findViewById(navIds[i]);
            nav.setSelected(i == page);
            nav.setAlpha(i == page ? 1f : 0.65f);
        }
        switch (page) {
            case 0: dashboard(); break;
            case 1: history(); break;
            case 2: reports(); break;
            case 3: settingsPage(); break;
        }
    }
    private void inflate(int layout) { LayoutInflater.from(this).inflate(layout, content, true); }
    private void text(int id, String value) { ((TextView)findViewById(id)).setText(value); }
    private long total(List<Transaction> list, String type, String prefix) {
        long sum = 0;
        for (Transaction t : list) if (type.equals(t.type) && t.date.startsWith(prefix)) sum += t.amount;
        return sum;
    }
    private void dashboard() {
        inflate(R.layout.page_dashboard);
        ProfilePhoto.show(this, findViewById(R.id.home_avatar));
        String name = settings.getString("display_name", "");
        text(R.id.profile_greeting, name.isEmpty() ? "Guest profile · Manage your name in Settings" : "Welcome, " + name);
        List<Transaction> all = db.all();
        long credit = total(all, "CREDIT", ""), debit = total(all, "DEBIT", "");
        String today = Money.date(System.currentTimeMillis());
        long todaySpent = total(all, "DEBIT", today), monthSpent = total(all, "DEBIT", today.substring(0, 7));
        text(R.id.balance, Money.display(this, db.balance()));
        text(R.id.overview_credit, "Money added   " + Money.display(this, credit));
        text(R.id.overview_debit, "Money spent   " + Money.display(this, debit));
        text(R.id.overview_text, "Transactions   " + all.size() + "\nToday spent   " + Money.display(this, todaySpent)
                + "\nThis month   " + Money.display(this, monthSpent));
        long income = total(all, "CREDIT", today.substring(0, 7));
        String mode = budgetMode();
        long limit = effectiveLimit(mode, income);
        String basis = "percent".equals(mode) ? settings.getInt("percent", 80) + "% of monthly income" : "Fixed monthly limit";
        ProgressBar progress = findViewById(R.id.budget_progress);
        if ("off".equals(mode)) {
            text(R.id.budget_status, "No limit set");
            text(R.id.limit_warning, "Choose an income percentage or a fixed rupee amount.");
            progress.setVisibility(View.GONE);
        } else if (limit == 0 && "percent".equals(mode)) {
            text(R.id.budget_status, "Waiting for monthly income");
            text(R.id.limit_warning, basis + "\nIncome " + Money.display(this, income) + " · Spent " + Money.display(this, monthSpent));
            progress.setVisibility(View.GONE);
        } else {
            int warning = settings.getInt("warning", 80);
            String status = MonthlyBudget.status(monthSpent, limit, warning);
            text(R.id.budget_status, status + " · " + MonthlyBudget.progress(monthSpent, limit) + "%");
            ((TextView)findViewById(R.id.budget_status)).setTextColor(
                    getColor(monthSpent >= limit || MonthlyBudget.progress(monthSpent, limit) >= warning ? R.color.debit : R.color.brand));
            long remaining = Math.max(0, limit - monthSpent);
            text(R.id.limit_warning, basis + "\nSpent " + Money.display(this, monthSpent) + " of " + Money.display(this, limit)
                    + "\nRemaining " + Money.display(this, remaining) + " · Alert at " + warning + "%");
            progress.setVisibility(View.VISIBLE);
            progress.setProgress(MonthlyBudget.progress(monthSpent, limit));
        }
        TextView manage = findViewById(R.id.manage_budget);
        manage.setText("off".equals(mode) ? "Set monthly limit" : "Edit monthly limit");
        manage.setOnClickListener(v -> { page = 3; showPage(); });
        findViewById(R.id.add_money).setOnClickListener(v -> openEntry("CREDIT", 0));
        findViewById(R.id.spend_money).setOnClickListener(v -> openEntry("DEBIT", 0));
        findViewById(R.id.view_all).setOnClickListener(v -> { page = 1; showPage(); });
        adapter.render(findViewById(R.id.recent_list), all.subList(0, Math.min(5, all.size())));
    }
    private void openEntry(String type, long id) {
        startActivity(new Intent(this, EntryActivity.class).putExtra("type", type).putExtra("id", id));
    }
    private void history() {
        inflate(R.layout.page_history);
        EditText input = findViewById(R.id.search);
        input.setText(search);
        setupSpinner(findViewById(R.id.type_filter), Arrays.asList("All types", "CREDIT", "DEBIT"), filterType, value -> {
            filterType = value; refreshHistory();
        });
        List<String> categories = new ArrayList<>();
        categories.add("All categories");
        for (String c : Categories.CREDIT) if (!categories.contains(c)) categories.add(c);
        for (String c : Categories.DEBIT) if (!categories.contains(c)) categories.add(c);
        setupSpinner(findViewById(R.id.category_filter), categories, filterCategory, value -> {
            filterCategory = value; refreshHistory();
        });
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                search = s.toString(); refreshHistory();
            }
            public void afterTextChanged(Editable e) {}
        });
        updateDateButton();
        findViewById(R.id.date_filter).setOnClickListener(v -> {
            showDateFilter();
        });
        findViewById(R.id.clear_filters).setOnClickListener(v -> {
            search = ""; filterType = "All types"; filterCategory = "All categories"; filterDate = "";
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(input.getWindowToken(), 0);
            showPage();
        });
        refreshHistory();
    }
    private void showDateFilter() {
        Calendar c = Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(this, (picker, year, month, day) -> {
            filterDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day);
            updateDateButton(); refreshHistory();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        dialog.setButton(android.content.DialogInterface.BUTTON_NEUTRAL, "Clear", (d, which) -> {
            filterDate = ""; updateDateButton(); refreshHistory();
        });
        dialog.show();
    }
    private void updateDateButton() { ((TextView)findViewById(R.id.date_filter)).setText(filterDate.isEmpty() ? "All dates" : filterDate); }
    private interface Selection { void select(String value); }
    private void setupSpinner(Spinner spinner, List<String> values, String selected, Selection callback) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, values);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(a);
        spinner.setSelection(Math.max(0, values.indexOf(selected)));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (page == 1) callback.select(values.get(position));
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }
    private void refreshHistory() {
        LinearLayout list = findViewById(R.id.history_list);
        if (list == null) return;
        List<Transaction> result = new ArrayList<>();
        String query = search.trim().toLowerCase(Locale.ROOT);
        for (Transaction t : db.all()) {
            if (!filterType.equals("All types") && !filterType.equals(t.type)) continue;
            if (!filterCategory.equals("All categories") && !filterCategory.equals(t.category)) continue;
            if (!filterDate.isEmpty() && !filterDate.equals(t.date)) continue;
            if (!(t.category + " " + t.description).toLowerCase(Locale.ROOT).contains(query)) continue;
            result.add(t);
        }
        adapter.render(list, result);
    }
    private void details(Transaction t) {
        TextView body = (TextView)LayoutInflater.from(this).inflate(R.layout.dialog_details, null);
        body.setText("Type   " + t.type + "\nAmount   " + Money.display(this, t.amount) + "\nCategory   " + t.category
                + "\nDate   " + t.date + "\nTime   " + Money.time(t.createdAt)
                + "\nNotes   " + (t.description.isEmpty() ? "—" : t.description));
        new AlertDialog.Builder(this).setTitle("Transaction details").setView(body)
                .setPositiveButton("Edit", (d, w) -> openEntry(t.type, t.id))
                .setNegativeButton("Close", null)
                .setNeutralButton("Delete", (d, w) -> confirmDelete(t)).show();
    }
    private void confirmDelete(Transaction t) {
        new AlertDialog.Builder(this).setTitle("Delete transaction?")
                .setMessage("This will permanently remove the record and recalculate your balance.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> {
                    try { db.delete(t.id); showPage(); }
                    catch (IllegalArgumentException e) { new AlertDialog.Builder(this).setTitle("Unable to delete").setMessage(e.getMessage()).setPositiveButton("OK", null).show(); }
                }).show();
    }
    private void reports() {
        inflate(R.layout.page_reports);
        List<Transaction> all = db.all();
        text(R.id.report_totals, "Total income   " + Money.display(this, total(all, "CREDIT", ""))
                + "\nTotal expenses   " + Money.display(this, total(all, "DEBIT", ""))
                + "\nCurrent balance   " + Money.display(this, db.balance()));
        Map<String, Long> daily = new TreeMap<>(Collections.reverseOrder());
        Map<String, Long> monthly = new TreeMap<>(Collections.reverseOrder());
        Map<String, Long> categories = new LinkedHashMap<>();
        for (Transaction t : all) if ("DEBIT".equals(t.type)) {
            add(daily, t.date, t.amount); add(monthly, t.date.substring(0, 7), t.amount); add(categories, t.category, t.amount);
        }
        chart(R.id.daily_chart, daily, 7);
        chart(R.id.monthly_chart, monthly, 6);
        chart(R.id.category_chart, categories, Integer.MAX_VALUE);
    }
    private void add(Map<String, Long> map, String key, long amount) { map.put(key, map.getOrDefault(key, 0L) + amount); }
    private void chart(int id, Map<String, Long> values, int maxRows) {
        LinearLayout box = findViewById(id);
        if (values.isEmpty()) { adapter.render(box, Collections.emptyList()); return; }
        long max = Collections.max(values.values());
        int count = 0;
        for (Map.Entry<String, Long> entry : values.entrySet()) {
            if (count++ >= maxRows) break;
            View row = LayoutInflater.from(this).inflate(R.layout.item_chart, box, false);
            ((TextView)row.findViewById(R.id.chart_label)).setText(entry.getKey() + "   ·   " + Money.display(this, entry.getValue()));
            ((ProgressBar)row.findViewById(R.id.chart_bar)).setProgress((int)(100.0 * entry.getValue() / max));
            box.addView(row);
        }
    }
    private String budgetMode() {
        // Preserve limits saved by older versions of the app.
        return settings.getString("budget_mode", settings.getLong("limit", 0) > 0 ? "fixed" : "off");
    }
    private long effectiveLimit(String mode, long income) {
        if ("percent".equals(mode)) return MonthlyBudget.percentageLimit(income, settings.getInt("percent", 80));
        if ("fixed".equals(mode)) return settings.getLong("limit", 0);
        return 0;
    }
    private void settingsPage() {
        inflate(R.layout.page_settings);
        ImageView avatar = findViewById(R.id.settings_avatar);
        ProfilePhoto.show(this, avatar);
        findViewById(R.id.choose_photo).setOnClickListener(v -> photoPicker.launch("image/*"));
        findViewById(R.id.remove_photo).setOnClickListener(v -> {
            ProfilePhoto.remove(this);
            ProfilePhoto.show(this, avatar);
            Toast.makeText(this, "Profile photo removed", Toast.LENGTH_SHORT).show();
        });
        EditText username = findViewById(R.id.username_input);
        username.setText(settings.getString("display_name", ""));
        findViewById(R.id.save_username).setOnClickListener(v -> {
            String name = username.getText().toString().trim();
            if (name.isEmpty()) { username.setError("Enter a display name or use the guest profile."); return; }
            settings.edit().putString("display_name", name).apply();
            Toast.makeText(this, "Display name saved", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.guest_profile).setOnClickListener(v -> {
            settings.edit().remove("display_name").apply();
            username.setText("");
            ProfilePhoto.remove(this);
            ProfilePhoto.show(this, avatar);
            Toast.makeText(this, "Guest profile active", Toast.LENGTH_SHORT).show();
        });
        RadioGroup modes = findViewById(R.id.limit_mode);
        RadioGroup warnings = findViewById(R.id.warning_group);
        EditText percent = findViewById(R.id.percent_input);
        EditText fixed = findViewById(R.id.limit_input);
        SeekBar percentSlider = findViewById(R.id.percent_slider);
        SeekBar amountSlider = findViewById(R.id.amount_slider);
        String mode = budgetMode();
        modes.check("percent".equals(mode) ? R.id.mode_percent : R.id.mode_fixed);
        percent.setText(String.valueOf(settings.getInt("percent", 80)));
        long limit = settings.getLong("limit", 0);
        if (limit > 0) fixed.setText(String.format(Locale.US, "%d.%02d", limit / 100, limit % 100));
        else fixed.setText("10000");
        int warning = settings.getInt("warning", 80);
        warnings.check(warning == 90 ? R.id.warn_90 : warning == 100 ? R.id.warn_100 : R.id.warn_80);
        List<Transaction> all = db.all();
        String month = Money.date(System.currentTimeMillis()).substring(0, 7);
        long income = total(all, "CREDIT", month), spent = total(all, "DEBIT", month);
        Runnable preview = () -> {
            boolean byPercent = modes.getCheckedRadioButtonId() == R.id.mode_percent;
            findViewById(R.id.percent_options).setVisibility(byPercent ? View.VISIBLE : View.GONE);
            findViewById(R.id.fixed_options).setVisibility(byPercent ? View.GONE : View.VISIBLE);
            try {
                percentSlider.setProgress(MonthlyBudget.parsePercent(percent.getText().toString().trim()) - 1);
            } catch (IllegalArgumentException ignored) {}
            try {
                long value = Money.parse(fixed.getText().toString().trim());
                amountSlider.setProgress((int)Math.max(0, Math.min(99, value / 100000 - 1)));
            } catch (IllegalArgumentException ignored) {}
            String message = "Income  " + Money.display(this, income) + "\nSpent  " + Money.display(this, spent);
            try {
                long cap = byPercent ? MonthlyBudget.percentageLimit(income,
                        MonthlyBudget.parsePercent(percent.getText().toString().trim()))
                        : Money.parse(fixed.getText().toString().trim());
                int alert = warningPoint(warnings);
                message += "\nLimit  " + Money.display(this, cap);
                if (byPercent && income == 0) message += "\nAdd income to calculate your limit.";
                else message += "\nWarning at  " + Money.display(this, MonthlyBudget.percentageLimit(cap, alert));
            } catch (IllegalArgumentException e) { message += "\nEnter a valid limit to preview."; }
            text(R.id.budget_preview, message);
        };
        percentSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) percent.setText(String.valueOf(progress + 1));
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        amountSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) fixed.setText(String.valueOf((progress + 1) * 1000));
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        modes.setOnCheckedChangeListener((group, checked) -> preview.run());
        warnings.setOnCheckedChangeListener((group, checked) -> preview.run());
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { preview.run(); }
            public void afterTextChanged(Editable e) {}
        };
        percent.addTextChangedListener(watcher);
        fixed.addTextChangedListener(watcher);
        findViewById(R.id.preset_80).setOnClickListener(v -> percent.setText("80"));
        findViewById(R.id.preset_90).setOnClickListener(v -> percent.setText("90"));
        findViewById(R.id.preset_5000).setOnClickListener(v -> fixed.setText("5000"));
        findViewById(R.id.preset_10000).setOnClickListener(v -> fixed.setText("10000"));
        findViewById(R.id.save_limit).setOnClickListener(v -> {
            boolean byPercent = modes.getCheckedRadioButtonId() == R.id.mode_percent;
            try {
                SharedPreferences.Editor editor = settings.edit()
                        .putString("budget_mode", byPercent ? "percent" : "fixed")
                        .putInt("warning", warningPoint(warnings));
                if (byPercent) editor.putInt("percent", MonthlyBudget.parsePercent(percent.getText().toString().trim()));
                else editor.putLong("limit", Money.parse(fixed.getText().toString().trim()));
                ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE))
                        .hideSoftInputFromWindow(fixed.getWindowToken(), 0);
                editor.apply();
                Toast.makeText(this, "Monthly limit saved", Toast.LENGTH_SHORT).show();
                page = 0; showPage();
            } catch (IllegalArgumentException e) { (byPercent ? percent : fixed).setError(e.getMessage()); }
        });
        findViewById(R.id.clear_limit).setOnClickListener(v -> {
            settings.edit().putString("budget_mode", "off").apply();
            Toast.makeText(this, "Monthly limit turned off", Toast.LENGTH_SHORT).show();
            page = 0; showPage();
        });
        preview.run();
    }
    private int warningPoint(RadioGroup group) {
        int id = group.getCheckedRadioButtonId();
        return id == R.id.warn_90 ? 90 : id == R.id.warn_100 ? 100 : 80;
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", page); state.putString("search", search); state.putString("type", filterType);
        state.putString("category", filterCategory); state.putString("date", filterDate);
    }
    @Override protected void onDestroy() { if (db != null) db.close(); super.onDestroy(); }
}
