package com.example.moneymanager;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Stores settings isolated per authenticated user, while keeping global theme appearance in "settings".
 */
public final class UserPreferences {
    private static final String GLOBAL_PREFS = "settings";

    private UserPreferences() {}

    public static SharedPreferences global(Context context) {
        return context.getSharedPreferences(GLOBAL_PREFS, Context.MODE_PRIVATE);
    }

    public static SharedPreferences forUser(Context context, String uid) {
        if (uid == null || uid.trim().isEmpty()) {
            return global(context);
        }
        return context.getSharedPreferences("user_prefs_" + uid, Context.MODE_PRIVATE);
    }

    public static SharedPreferences current(Context context) {
        return forUser(context, SessionManager.getCurrentUserId(context));
    }

    public static int themeMode(Context context) {
        return global(context).getInt("theme_mode", -1);
    }

    public static void setThemeMode(Context context, int mode) {
        global(context).edit().putInt("theme_mode", mode).apply();
    }

    public static String currency(Context context) {
        return current(context).getString("currency", "NPR");
    }

    public static void setCurrency(Context context, String currency) {
        current(context).edit().putString("currency", currency).apply();
    }

    public static boolean amountsHidden(Context context) {
        return current(context).getBoolean("amounts_hidden", false);
    }

    public static void setAmountsHidden(Context context, boolean hidden) {
        current(context).edit().putBoolean("amounts_hidden", hidden).apply();
    }

    public static String budgetMode(Context context) {
        SharedPreferences prefs = current(context);
        return prefs.getString("budget_mode", prefs.getLong("limit", 0) > 0 ? "fixed" : "off");
    }

    public static int budgetPercent(Context context) {
        return current(context).getInt("percent", 80);
    }

    public static long budgetLimit(Context context) {
        return current(context).getLong("limit", 0);
    }

    public static int budgetWarning(Context context) {
        return current(context).getInt("warning", 80);
    }

    public static void saveBudget(Context context, String mode, int percent, long limit, int warning) {
        SharedPreferences.Editor editor = current(context).edit()
                .putString("budget_mode", mode)
                .putInt("warning", warning);
        if ("percent".equals(mode)) {
            editor.putInt("percent", percent);
        } else if ("fixed".equals(mode)) {
            editor.putLong("limit", limit);
        }
        editor.apply();
    }

    public static void turnOffBudget(Context context) {
        current(context).edit().putString("budget_mode", "off").apply();
    }

    public static boolean isAppLockEnabled(Context context) {
        return isAppLockEnabledForUser(context, SessionManager.getCurrentUserId(context));
    }

    public static void setAppLockEnabled(Context context, boolean enabled) {
        setAppLockEnabledForUser(context, SessionManager.getCurrentUserId(context), enabled);
    }

    public static boolean isAppLockEnabledForUser(Context context, String uid) {
        if (uid == null || uid.trim().isEmpty()) return false;
        return forUser(context, uid).getBoolean("app_lock_enabled", false);
    }

    public static boolean hasConfiguredAppLockForUser(Context context, String uid) {
        if (uid == null || uid.trim().isEmpty()) return false;
        return forUser(context, uid).getBoolean("app_lock_configured", false);
    }

    public static void setAppLockEnabledForUser(Context context, String uid, boolean enabled) {
        if (uid == null || uid.trim().isEmpty()) return;
        forUser(context, uid).edit()
                .putBoolean("app_lock_enabled", enabled)
                .putBoolean("app_lock_configured", true)
                .apply();
    }

    public static String lastAlertMarker(Context context, String key) {
        return current(context).getString("alert_" + key, "");
    }

    public static void setLastAlertMarker(Context context, String key, String value) {
        current(context).edit().putString("alert_" + key, value).apply();
    }

    public static long lastCloudSyncAt(Context context) {
        return current(context).getLong("last_cloud_sync_at", 0L);
    }

    public static void setLastCloudSyncAt(Context context, long timestamp) {
        current(context).edit().putLong("last_cloud_sync_at", timestamp).apply();
    }

    public static void migrateLegacyPrefsToUser(Context context, String uid) {
        SharedPreferences legacy = global(context);
        SharedPreferences target = forUser(context, uid);
        if (target.getBoolean("legacy_prefs_migrated", false)) return;
        SharedPreferences.Editor editor = target.edit();
        if (legacy.contains("currency")) editor.putString("currency", legacy.getString("currency", "NPR"));
        if (legacy.contains("budget_mode")) editor.putString("budget_mode", legacy.getString("budget_mode", "off"));
        if (legacy.contains("limit")) editor.putLong("limit", legacy.getLong("limit", 0));
        if (legacy.contains("percent")) editor.putInt("percent", legacy.getInt("percent", 80));
        if (legacy.contains("warning")) editor.putInt("warning", legacy.getInt("warning", 80));
        if (legacy.contains("amounts_hidden")) editor.putBoolean("amounts_hidden", legacy.getBoolean("amounts_hidden", false));
        editor.putBoolean("legacy_prefs_migrated", true);
        editor.apply();
        if (SessionManager.GUEST_UID.equals(uid)) {
            String legacyDisplayName = legacy.getString("display_name", "");
            if (legacyDisplayName != null && !legacyDisplayName.trim().isEmpty()
                    && "Guest".equalsIgnoreCase(SessionManager.getCurrentUserName(context))) {
                SessionManager.updateCachedName(context, legacyDisplayName.trim());
            }
        }
    }

    public static void migrateUserPrefs(Context context, String fromUid, String toUid) {
        if (fromUid == null || toUid == null || fromUid.equals(toUid)) return;
        SharedPreferences source = forUser(context, fromUid);
        SharedPreferences target = forUser(context, toUid);
        SharedPreferences.Editor editor = target.edit();
        if (source.contains("currency")) editor.putString("currency", source.getString("currency", "NPR"));
        if (source.contains("budget_mode")) editor.putString("budget_mode", source.getString("budget_mode", "off"));
        if (source.contains("limit")) editor.putLong("limit", source.getLong("limit", 0));
        if (source.contains("percent")) editor.putInt("percent", source.getInt("percent", 80));
        if (source.contains("warning")) editor.putInt("warning", source.getInt("warning", 80));
        if (source.contains("amounts_hidden")) editor.putBoolean("amounts_hidden", source.getBoolean("amounts_hidden", false));
        editor.apply();
        source.edit().clear().apply();
    }
}
