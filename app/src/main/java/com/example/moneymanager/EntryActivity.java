package com.example.moneymanager;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.List;
import java.util.Locale;

public class EntryActivity extends BaseActivity {
    private static final String[] PAYMENT_METHODS = {
            "Cash", "Bank transfer", "Card", "Mobile wallet", "Cheque", "Other", "Unspecified"
    };
    private static final String[] FREQUENCIES = {
            "Monthly", "Weekly", "Daily", "Yearly"
    };

    private MoneyDatabase db;
    private TextInputLayout amountLayout, categoryLayout;
    private TextInputEditText amountInput, descriptionInput, notesInput;
    private AutoCompleteTextView categoryDropdown, paymentDropdown, frequencyDropdown;
    private MaterialButton dateButton, saveButton;
    private MaterialButtonToggleGroup typeToggle;
    private MaterialSwitch recurringSwitch;
    private View frequencyLayout;
    private String date, type;
    private long id;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!SessionManager.hasActiveSession(this)) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        db = new MoneyDatabase(this);
        id = getIntent().getLongExtra("id", 0);
        type = getIntent().getStringExtra("type");
        if (!"CREDIT".equals(type) && !"DEBIT".equals(type)) {
            type = "DEBIT";
        }
        setContentView(R.layout.activity_entry);
        fitSystemBars();

        amountLayout = findViewById(R.id.amount_layout);
        categoryLayout = findViewById(R.id.category_layout);
        amountInput = findViewById(R.id.amount_input);
        descriptionInput = findViewById(R.id.description_input);
        notesInput = findViewById(R.id.notes_input);
        categoryDropdown = findViewById(R.id.category_input);
        paymentDropdown = findViewById(R.id.payment_input);
        frequencyDropdown = findViewById(R.id.frequency_input);
        dateButton = findViewById(R.id.date_input);
        saveButton = findViewById(R.id.save_entry);
        typeToggle = findViewById(R.id.type_toggle);
        recurringSwitch = findViewById(R.id.recurring_switch);
        frequencyLayout = findViewById(R.id.frequency_layout);

        amountLayout.setHint("Amount (" + Money.currencyCode(this) + ")");

        ArrayAdapter<String> methodAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, PAYMENT_METHODS);
        paymentDropdown.setAdapter(methodAdapter);
        paymentDropdown.setText(PAYMENT_METHODS[0], false);

        ArrayAdapter<String> freqAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, FREQUENCIES);
        frequencyDropdown.setAdapter(freqAdapter);
        frequencyDropdown.setText(FREQUENCIES[0], false);

        date = Money.date(System.currentTimeMillis());

        if (id != 0) {
            Transaction found = db.byId(id);
            if (found == null) {
                finish();
                return;
            }
            type = found.type;
            amountInput.setText(String.format(Locale.US, "%d.%02d", found.amount / 100, found.amount % 100));
            descriptionInput.setText(found.description);
            notesInput.setText(found.notes);
            date = found.date;
            paymentDropdown.setText(found.paymentMethod, false);
            typeToggle.setVisibility(View.GONE);
            findViewById(R.id.recurring_section).setVisibility(View.GONE);
        } else {
            typeToggle.check("CREDIT".equals(type) ? R.id.btn_type_credit : R.id.btn_type_debit);
            typeToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                if (!isChecked) return;
                type = checkedId == R.id.btn_type_credit ? "CREDIT" : "DEBIT";
                updateHeaderAndCategories(null);
            });
        }

        if (state != null) {
            date = state.getString("date", date);
            type = state.getString("type", type);
        }

        updateHeaderAndCategories(id != 0 ? db.byId(id).category : null);
        dateButton.setText(date);
        dateButton.setOnClickListener(v -> chooseDate());
        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.add_custom_category).setOnClickListener(v -> promptNewCategory());

        recurringSwitch.setOnCheckedChangeListener((button, checked) ->
                frequencyLayout.setVisibility(checked ? View.VISIBLE : View.GONE));

        saveButton.setOnClickListener(v -> save());
    }

    private void updateHeaderAndCategories(String preferredCategory) {
        boolean credit = "CREDIT".equals(type);
        ((TextView) findViewById(R.id.entry_title)).setText(
                id != 0 ? "Edit transaction" : (credit ? "Add income" : "Add expense"));
        categoryLayout.setHint(credit ? "Income source" : "Expense category");

        List<String> categories = db.categories(type);
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, categories);
        categoryDropdown.setAdapter(catAdapter);
        if (preferredCategory != null && categories.contains(preferredCategory)) {
            categoryDropdown.setText(preferredCategory, false);
        } else if (!categories.isEmpty()) {
            categoryDropdown.setText(categories.get(0), false);
        }
    }

    private void promptNewCategory() {
        EditText input = new EditText(this);
        input.setHint("Category name");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("New " + ("CREDIT".equals(type) ? "income" : "expense") + " category")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Enter a category name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    db.addCategory(type, name);
                    updateHeaderAndCategories(name);
                    Toast.makeText(this, "Category added", Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void chooseDate() {
        String[] parts = date.split("-");
        new DatePickerDialog(
                this,
                (picker, year, month, day) -> {
                    date = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day);
                    dateButton.setText(date);
                },
                Integer.parseInt(parts[0]),
                Integer.parseInt(parts[1]) - 1,
                Integer.parseInt(parts[2])
        ).show();
    }

    private void save() {
        amountLayout.setError(null);
        categoryLayout.setError(null);
        String rawAmount = amountInput.getText() == null ? "" : amountInput.getText().toString().trim();
        String chosenCategory = categoryDropdown.getText() == null ? "" : categoryDropdown.getText().toString().trim();
        String chosenPayment = paymentDropdown.getText() == null ? "Unspecified" : paymentDropdown.getText().toString().trim();
        String desc = descriptionInput.getText() == null ? "" : descriptionInput.getText().toString().trim();
        String notes = notesInput.getText() == null ? "" : notesInput.getText().toString().trim();

        if (chosenCategory.isEmpty()) {
            categoryLayout.setError("Please select a category.");
            return;
        }

        saveButton.setEnabled(false);
        try {
            long value = Money.parse(rawAmount);
            Transaction t = new Transaction(type, value, chosenCategory, desc, date);
            t.id = id;
            t.notes = notes;
            t.paymentMethod = chosenPayment.isEmpty() ? "Unspecified" : chosenPayment;
            db.save(t);

            if (id == 0 && recurringSwitch.isChecked()) {
                String freqLabel = frequencyDropdown.getText() == null ? "Monthly" : frequencyDropdown.getText().toString().trim().toUpperCase(Locale.ROOT);
                String freq = RecurringTransaction.FREQ_MONTHLY;
                if (freqLabel.contains("DAILY")) freq = RecurringTransaction.FREQ_DAILY;
                else if (freqLabel.contains("WEEKLY")) freq = RecurringTransaction.FREQ_WEEKLY;
                else if (freqLabel.contains("YEARLY")) freq = RecurringTransaction.FREQ_YEARLY;

                String nextDate = RecurringProcessor.advanceDate(date, freq);
                RecurringTransaction rule = new RecurringTransaction(type, value, chosenCategory, desc, t.paymentMethod, freq, nextDate);
                rule.notes = notes;
                rule.lastRunDate = date;
                db.saveRecurring(rule);
            }

            BudgetNotificationHelper.evaluateAndNotify(this, db);
            setResult(RESULT_OK);
            finish();
        } catch (IllegalArgumentException e) {
            saveButton.setEnabled(true);
            String msg = e.getMessage();
            if (Money.hidden(this) && msg != null && msg.startsWith("Insufficient Balance")) {
                msg = "Insufficient balance for this expense.";
            }
            new AlertDialog.Builder(this)
                    .setTitle("Unable to save")
                    .setMessage(msg)
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("date", date);
        state.putString("type", type);
    }

    @Override
    protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }
}
