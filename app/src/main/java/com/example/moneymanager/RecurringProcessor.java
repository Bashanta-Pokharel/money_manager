package com.example.moneymanager;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Processes scheduled recurring income and expense rules up to the current date,
 * advancing run dates safely while respecting balance validation.
 */
public final class RecurringProcessor {
    private static final int MAX_CATCHUP_OCCURRENCES = 24;

    public static final class ProcessResult {
        public int postedCount;
        public final List<String> skippedReasons = new ArrayList<>();
    }

    private RecurringProcessor() {}

    public static ProcessResult processDue(MoneyDatabase db, String todayDate) {
        ProcessResult result = new ProcessResult();
        if (db.activeUserId().isEmpty()) return result;

        for (RecurringTransaction rule : db.allRecurring()) {
            if (!rule.active) continue;
            String nextDate = rule.nextRunDate;
            String lastDate = rule.lastRunDate;
            int safety = 0;

            while (nextDate != null && nextDate.compareTo(todayDate) <= 0 && safety < MAX_CATCHUP_OCCURRENCES) {
                safety++;
                if (nextDate.equals(lastDate)) {
                    nextDate = advanceDate(nextDate, rule.frequency);
                    continue;
                }
                Transaction tx = new Transaction(
                        rule.type,
                        rule.amount,
                        rule.category,
                        rule.description.isEmpty() ? rule.category + " (Recurring)" : rule.description,
                        nextDate
                );
                tx.notes = rule.notes.isEmpty() ? "Auto-posted recurring (" + rule.frequency.toLowerCase(Locale.ROOT) + ")" : rule.notes;
                tx.paymentMethod = rule.paymentMethod;
                tx.remoteId = "rec_" + rule.id + "_" + nextDate;

                try {
                    boolean inserted = db.importTransactionIdempotent(tx);
                    if (inserted) {
                        result.postedCount++;
                    } else if ("DEBIT".equals(rule.type) && db.balance() < rule.amount) {
                        result.skippedReasons.add(rule.category + " (" + nextDate + "): insufficient balance");
                        nextDate = advanceDate(nextDate, rule.frequency);
                        break;
                    }
                } catch (IllegalArgumentException e) {
                    result.skippedReasons.add(rule.category + " (" + nextDate + "): " + e.getMessage());
                    break;
                }
                lastDate = nextDate;
                nextDate = advanceDate(nextDate, rule.frequency);
            }
            if (!nextDate.equals(rule.nextRunDate) || !lastDate.equals(rule.lastRunDate)) {
                db.updateRecurringRunDates(rule.id, lastDate, nextDate);
            }
        }
        return result;
    }

    public static String advanceDate(String isoDate, String frequency) {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        fmt.setLenient(false);
        try {
            Date parsed = fmt.parse(isoDate);
            if (parsed == null) return isoDate;
            Calendar cal = Calendar.getInstance();
            cal.setTime(parsed);
            if (RecurringTransaction.FREQ_DAILY.equals(frequency)) {
                cal.add(Calendar.DAY_OF_YEAR, 1);
            } else if (RecurringTransaction.FREQ_WEEKLY.equals(frequency)) {
                cal.add(Calendar.DAY_OF_YEAR, 7);
            } else if (RecurringTransaction.FREQ_YEARLY.equals(frequency)) {
                cal.add(Calendar.YEAR, 1);
            } else {
                cal.add(Calendar.MONTH, 1);
            }
            return fmt.format(cal.getTime());
        } catch (ParseException e) {
            return isoDate;
        }
    }
}
