package com.example.moneymanager;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Money {
    private Money() {}
    public static boolean hidden(android.content.Context context) {
        return context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                .getBoolean("amounts_hidden", false);
    }
    public static String display(android.content.Context context, long paisa) {
        return hidden(context) ? "Rs. ••••" : format(paisa);
    }
    public static String format(long paisa) {
        return "Rs. " + String.format(Locale.US, "%,d.%02d", paisa / 100, paisa % 100);
    }
    public static long parse(String input) {
        if (!input.matches("[0-9]+(\\.[0-9]{1,2})?")) throw new IllegalArgumentException("Enter a positive amount with up to 2 decimal places.");
        try {
            long value = new BigDecimal(input).movePointRight(2).longValueExact();
            if (value <= 0 || value > 999999999999L) throw new IllegalArgumentException("Amount must be between Rs. 0.01 and Rs. 9,999,999,999.99.");
            return value;
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Amount is too large.");
        }
    }
    public static String date(long time) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(time));
    }
    public static String time(long time) {
        return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(time));
    }
}
