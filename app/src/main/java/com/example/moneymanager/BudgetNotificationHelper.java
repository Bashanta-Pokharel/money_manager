package com.example.moneymanager;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates monthly and category budget thresholds (80% warning and 100% exceeded)
 * and posts real Android notifications without duplicating alerts for the same state.
 */
public final class BudgetNotificationHelper {
    public static final String CHANNEL_ID = "budget_alerts";

    public static final class AlertResult {
        public final boolean exceeded;
        public final String title;
        public final String message;

        public AlertResult(boolean exceeded, String title, String message) {
            this.exceeded = exceeded;
            this.title = title;
            this.message = message;
        }
    }

    private BudgetNotificationHelper() {}

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) return;
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Budget Alerts",
                        NotificationManager.IMPORTANCE_HIGH
                );
                channel.setDescription("Alerts when monthly or category spending reaches 80% or exceeds budget.");
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static boolean canPostNotifications(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true;
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static List<AlertResult> evaluateAndNotify(Context context, MoneyDatabase db) {
        List<AlertResult> newlyTriggered = new ArrayList<>();
        String uid = SessionManager.getCurrentUserId(context);
        if (uid == null || uid.isEmpty()) return newlyTriggered;

        ensureChannel(context);
        List<Transaction> all = db.all();
        String month = Money.date(System.currentTimeMillis()).substring(0, 7);

        long monthIncome = 0;
        long monthSpent = 0;
        for (Transaction t : all) {
            if (!t.date.startsWith(month)) continue;
            if ("CREDIT".equals(t.type)) monthIncome += t.amount;
            else if ("DEBIT".equals(t.type)) monthSpent += t.amount;
        }

        String mode = UserPreferences.budgetMode(context);
        long overallCap = 0;
        if ("percent".equals(mode)) {
            overallCap = MonthlyBudget.percentageLimit(monthIncome, UserPreferences.budgetPercent(context));
        } else if ("fixed".equals(mode)) {
            overallCap = UserPreferences.budgetLimit(context);
        }
        int warningThreshold = UserPreferences.budgetWarning(context);

        if (overallCap > 0) {
            int pct = MonthlyBudget.progress(monthSpent, overallCap);
            if (monthSpent > overallCap) {
                String marker = month + ":over:" + overallCap;
                if (!marker.equals(UserPreferences.lastAlertMarker(context, "monthly"))) {
                    UserPreferences.setLastAlertMarker(context, "monthly", marker);
                    AlertResult alert = new AlertResult(
                            true,
                            "Monthly budget exceeded",
                            "You have spent " + Money.display(context, monthSpent)
                                    + " against your " + Money.display(context, overallCap) + " limit."
                    );
                    newlyTriggered.add(alert);
                    postNotification(context, 1001, alert.title, alert.message);
                }
            } else if (pct >= warningThreshold) {
                String marker = month + ":warn:" + warningThreshold + ":" + overallCap;
                if (!marker.equals(UserPreferences.lastAlertMarker(context, "monthly"))) {
                    UserPreferences.setLastAlertMarker(context, "monthly", marker);
                    AlertResult alert = new AlertResult(
                            false,
                            "Budget warning (" + pct + "%)",
                            "You have used " + pct + "% of your monthly budget ("
                                    + Money.display(context, monthSpent) + " of " + Money.display(context, overallCap) + ")."
                    );
                    newlyTriggered.add(alert);
                    postNotification(context, 1001, alert.title, alert.message);
                }
            }
        }

        List<CategoryBudget> catBudgets = db.allCategoryBudgets();
        int catNotifId = 2000;
        for (CategoryBudget cb : catBudgets) {
            catNotifId++;
            if (cb.amount <= 0) continue;
            long catSpent = 0;
            for (Transaction t : all) {
                if ("DEBIT".equals(t.type) && cb.category.equals(t.category) && t.date.startsWith(month)) {
                    catSpent += t.amount;
                }
            }
            int pct = MonthlyBudget.progress(catSpent, cb.amount);
            if (catSpent > cb.amount) {
                String marker = month + ":over:" + cb.amount;
                if (!marker.equals(UserPreferences.lastAlertMarker(context, "cat_" + cb.category))) {
                    UserPreferences.setLastAlertMarker(context, "cat_" + cb.category, marker);
                    AlertResult alert = new AlertResult(
                            true,
                            cb.category + " budget exceeded",
                            cb.category + " spending is " + Money.display(context, catSpent)
                                    + " (limit " + Money.display(context, cb.amount) + ")."
                    );
                    newlyTriggered.add(alert);
                    postNotification(context, catNotifId, alert.title, alert.message);
                }
            } else if (pct >= 80) {
                String marker = month + ":warn:" + cb.amount;
                if (!marker.equals(UserPreferences.lastAlertMarker(context, "cat_" + cb.category))) {
                    UserPreferences.setLastAlertMarker(context, "cat_" + cb.category, marker);
                    AlertResult alert = new AlertResult(
                            false,
                            cb.category + " at " + pct + "% of budget",
                            cb.category + " spent " + Money.display(context, catSpent)
                                    + " of " + Money.display(context, cb.amount) + "."
                    );
                    newlyTriggered.add(alert);
                    postNotification(context, catNotifId, alert.title, alert.message);
                }
            }
        }

        return newlyTriggered;
    }

    public static void postNotification(Context context, int notificationId, String title, String text) {
        if (!canPostNotifications(context)) return;
        try {
            Intent intent = new Intent(context, MainActivity.class).putExtra("initial_tab", 2);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pending = PendingIntent.getActivity(
                    context,
                    notificationId,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );
            NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_wallet)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(pending);
            NotificationManagerCompat.from(context).notify(notificationId, builder.build());
        } catch (SecurityException ignored) {}
    }
}
