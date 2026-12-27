package com.example.moneymanager;

/** Monthly spending cap. All monetary values are in paisa. */
public final class MonthlyBudget {
    private MonthlyBudget() {}
    public static long percentageLimit(long monthlyCredit, int percent) {
        if (monthlyCredit < 0 || percent < 1 || percent > 100)
            throw new IllegalArgumentException("Choose a percentage from 1 to 100.");
        // Split the calculation to avoid overflowing when credit is large.
        return (monthlyCredit / 100) * percent + (monthlyCredit % 100) * percent / 100;
    }
    public static int parsePercent(String value) {
        try {
            int percent = Integer.parseInt(value);
            if (percent >= 1 && percent <= 100) return percent;
        } catch (NumberFormatException ignored) {}
        throw new IllegalArgumentException("Enter a whole percentage from 1 to 100.");
    }
    public static int progress(long spent, long limit) {
        if (limit <= 0) return 0;
        return (int)Math.min(100, (spent / (double)limit) * 100);
    }
    public static String status(long spent, long limit, int warning) {
        if (limit <= 0) return "Waiting for monthly income";
        if (spent > limit) return "Over limit";
        if (spent == limit) return "Limit reached";
        if (progress(spent, limit) >= warning) return "Approaching limit";
        return "Within limit";
    }
}
