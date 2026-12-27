package com.example.moneymanager;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.Calendar;
import java.util.Locale;

public class EntryActivity extends BaseActivity {
    private MoneyDatabase db;
    private EditText amount, description;
    private Spinner category;
    private Button dateButton;
    private String date, type;
    private long id;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        db = new MoneyDatabase(this);
        id = getIntent().getLongExtra("id", 0);
        type = getIntent().getStringExtra("type");
        if (!"CREDIT".equals(type) && !"DEBIT".equals(type)) { finish(); return; }
        setContentView(R.layout.activity_entry);
        fitSystemBars();
        amount = findViewById(R.id.amount_input);
        description = findViewById(R.id.description_input);
        category = findViewById(R.id.category_input);
        dateButton = findViewById(R.id.date_input);
        boolean credit = "CREDIT".equals(type);
        ((TextView)findViewById(R.id.entry_title)).setText(id != 0 ? "Edit transaction" : credit ? "Add money" : "Spend money");
        ((TextView)findViewById(R.id.category_label)).setText(credit ? "Source" : "Expense category");
        String[] categories = credit ? Categories.CREDIT : Categories.DEBIT;
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, categories);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        category.setAdapter(adapter);
        date = Money.date(System.currentTimeMillis());
        if (id != 0) {
            Transaction found = null;
            for (Transaction t : db.all()) if (t.id == id) { found = t; break; }
            if (found == null) { finish(); return; }
            amount.setText(String.format(Locale.US, "%d.%02d", found.amount / 100, found.amount % 100));
            description.setText(found.description);
            date = found.date;
            for (int i = 0; i < categories.length; i++) if (categories[i].equals(found.category)) category.setSelection(i);
        }
        if (state != null) date = state.getString("date", date);
        dateButton.setText(date);
        dateButton.setOnClickListener(v -> chooseDate());
        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.save_entry).setOnClickListener(v -> save());
    }
    private void chooseDate() {
        String[] parts = date.split("-");
        new DatePickerDialog(this, (picker, year, month, day) -> {
            date = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day);
            dateButton.setText(date);
        }, Integer.parseInt(parts[0]), Integer.parseInt(parts[1])-1, Integer.parseInt(parts[2])).show();
    }
    private void save() {
        try {
            long value = Money.parse(amount.getText().toString().trim());
            Transaction t = new Transaction(type, value, category.getSelectedItem().toString(), description.getText().toString().trim(), date);
            t.id = id;
            db.save(t);
            setResult(RESULT_OK);
            finish();
        } catch (IllegalArgumentException e) {
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Unable to save").setMessage(Money.hidden(this) && e.getMessage() != null && e.getMessage().startsWith("Insufficient Balance") ? "Insufficient balance for this expense." : e.getMessage()).setPositiveButton("OK", null).show();
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) { super.onSaveInstanceState(state); state.putString("date", date); }
    @Override protected void onDestroy() { if (db != null) db.close(); super.onDestroy(); }
}
