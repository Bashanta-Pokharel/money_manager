package com.example.moneymanager;

import android.content.Context;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Money {
    private Money() {}

    public static boolean hidden(Context context) {
        return UserPreferences.amountsHidden(context);
    }

    public static String currencyCode(Context context) {
        return UserPreferences.currency(context);
    }

    public static String currencySymbol(Context context) {
        switch (currencyCode(context)) {
            case "INR": return "₹";
            case "USD": return "$";
            case "EUR": return "€";
            case "GBP": return "£";
            case "AUD": return "A$";
            case "JPY": return "¥";
            default: return "NPR";
        }
    }

    public static String display(Context context, long paisa) {
        String currency = currencyCode(context);
        if (hidden(context)) {
            return currency + " ••••";
        }
        long abs = Math.abs(paisa);
        String formatted = currency + " " + String.format(Locale.US, "%,d.%02d", abs / 100, abs % 100);
        return paisa < 0 ? "−" + formatted : formatted;
    }

    public static String displayShort(Context context, long paisa) {
        if (hidden(context)) return currencyCode(context) + " ••••";
        double units = paisa / 100.0;
        String code = currencySymbol(context);
        if (Math.abs(units) >= 1_000_000) {
            return code + " " + String.format(Locale.US, "%.1fM", units / 1_000_000.0);
        }
        if (Math.abs(units) >= 1_000) {
            return code + " " + String.format(Locale.US, "%.1fK", units / 1_000.0);
        }
        return code + " " + String.format(Locale.US, "%.0f", units);
    }

    public static String format(long paisa) {
        long abs = Math.abs(paisa);
        String s = "Rs. " + String.format(Locale.US, "%,d.%02d", abs / 100, abs % 100);
        return paisa < 0 ? "−" + s : s;
    }

    public static long parse(String input) {
        if (input == null || !input.matches("[0-9]+(\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException("Enter a positive amount with up to 2 decimal places.");
        }
        try {
            long value = new BigDecimal(input).movePointRight(2).longValueExact();
            if (value <= 0 || value > 999999999999L) {
                throw new IllegalArgumentException("Amount must be between Rs. 0.01 and Rs. 9,999,999,999.99.");
            }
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
