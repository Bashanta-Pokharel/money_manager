package com.example.moneymanager;

import android.app.DatePickerDialog;
import android.content.Context;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.Calendar;
import java.util.Locale;

/**
 * Shared calendar picker helper for selecting ISO yyyy-MM-dd dates of birth.
 */
final class DateInputHelper {
    private DateInputHelper() {}

    static void attachDobPicker(Context context, TextInputLayout layout, TextInputEditText field) {
        field.setShowSoftInputOnFocus(false);
        field.setOnClickListener(v -> showDobPicker(context, field));
        if (layout != null) {
            layout.setEndIconOnClickListener(v -> showDobPicker(context, field));
        }
    }

    static void showDobPicker(Context context, TextInputEditText field) {
        Calendar cal = Calendar.getInstance();
        int year = 2000;
        int month = 0;
        int day = 1;
        String current = field.getText() == null ? "" : field.getText().toString().trim();
        if (current.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            try {
                String[] parts = current.split("-");
                year = Integer.parseInt(parts[0]);
                month = Integer.parseInt(parts[1]) - 1;
                day = Integer.parseInt(parts[2]);
            } catch (NumberFormatException ignored) {}
        }
        DatePickerDialog dialog = new DatePickerDialog(
                context,
                (picker, y, m, d) -> {
                    field.setText(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d));
                    field.setError(null);
                },
                year, month, day
        );
        dialog.getDatePicker().setMaxDate(cal.getTimeInMillis());
        dialog.show();
    }
}
