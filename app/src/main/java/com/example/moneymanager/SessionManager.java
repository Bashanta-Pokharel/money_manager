package com.example.moneymanager;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Manages authenticated user sessions, biometric quick sign-in linkage, and local Guest mode with strict UID isolation.
 */
public final class SessionManager {
    public static final String GUEST_UID = "__guest_local__";

    private static final String PREFS = "app_session";
    private static final String KEY_UID = "logged_in_uid";
    private static final String KEY_EMAIL = "logged_in_email";
    private static final String KEY_NAME = "logged_in_name";
    private static final String KEY_REMEMBER = "remember_me";
    private static final String KEY_REMEMBERED_EMAIL = "remembered_email";
    private static final String KEY_GUEST = "is_guest";
    private static final String KEY_GUEST_NAME = "guest_display_name";
    private static final String KEY_BIOMETRIC_UID = "biometric_uid";
    private static final String KEY_BIOMETRIC_EMAIL = "biometric_email";
    private static final String KEY_BIOMETRIC_NAME = "biometric_name";

    private static volatile String activeUid;
    private static volatile String activeEmail;
    private static volatile String activeName;
    private static volatile boolean activeGuest = false;
    private static volatile boolean appUnlockedForProcess = false;
    private static volatile long lockGeneration = 0L;

    private SessionManager() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void startSession(Context context, User user, boolean rememberMe) {
        activeUid = user.uid;
        activeEmail = user.email;
        activeName = user.fullName;
        activeGuest = false;
        appUnlockedForProcess = true;
        SharedPreferences sp = prefs(context);
        SharedPreferences.Editor editor = sp.edit()
                .putBoolean(KEY_GUEST, false)
                .putBoolean(KEY_REMEMBER, rememberMe)
                .putString(KEY_REMEMBERED_EMAIL, user.email);
        if (rememberMe) {
            editor.putString(KEY_UID, user.uid)
                    .putString(KEY_EMAIL, user.email)
                    .putString(KEY_NAME, user.fullName);
        } else {
            editor.remove(KEY_UID)
                    .remove(KEY_EMAIL)
                    .remove(KEY_NAME);
        }
        if (user.uid.equals(sp.getString(KEY_BIOMETRIC_UID, ""))) {
            editor.putString(KEY_BIOMETRIC_EMAIL, user.email)
                    .putString(KEY_BIOMETRIC_NAME, user.fullName);
        }
        editor.apply();
    }

    public static void startGuestSession(Context context) {
        SharedPreferences sp = prefs(context);
        String savedGuestName = sp.getString(KEY_GUEST_NAME, "Guest");
        if (savedGuestName == null || savedGuestName.trim().isEmpty()) savedGuestName = "Guest";
        activeUid = GUEST_UID;
        activeEmail = "";
        activeName = savedGuestName;
        activeGuest = true;
        appUnlockedForProcess = true;
        sp.edit()
                .putBoolean(KEY_GUEST, true)
                .putBoolean(KEY_REMEMBER, true)
                .putString(KEY_UID, GUEST_UID)
                .putString(KEY_EMAIL, "")
                .putString(KEY_NAME, savedGuestName)
                .apply();
    }

    public static void updateCachedName(Context context, String fullName) {
        activeName = fullName;
        SharedPreferences sp = prefs(context);
        SharedPreferences.Editor editor = sp.edit();
        if (isGuest(context)) {
            editor.putString(KEY_GUEST_NAME, fullName);
            editor.putString(KEY_NAME, fullName);
        } else {
            if (sp.getBoolean(KEY_REMEMBER, false) && sp.contains(KEY_UID)) {
                editor.putString(KEY_NAME, fullName);
            }
            if (activeUid != null && activeUid.equals(sp.getString(KEY_BIOMETRIC_UID, ""))) {
                editor.putString(KEY_BIOMETRIC_NAME, fullName);
            }
        }
        editor.apply();
    }

    public static void setBiometricUser(Context context, User user) {
        if (user == null || user.uid == null || user.uid.trim().isEmpty() || GUEST_UID.equals(user.uid)) {
            return;
        }
        prefs(context).edit()
                .putString(KEY_BIOMETRIC_UID, user.uid)
                .putString(KEY_BIOMETRIC_EMAIL, user.email == null ? "" : user.email)
                .putString(KEY_BIOMETRIC_NAME, user.fullName == null ? "" : user.fullName)
                .apply();
    }

    public static void clearBiometricUser(Context context) {
        prefs(context).edit()
                .remove(KEY_BIOMETRIC_UID)
                .remove(KEY_BIOMETRIC_EMAIL)
                .remove(KEY_BIOMETRIC_NAME)
                .apply();
    }

    public static void clearBiometricUserIfMatches(Context context, String uid) {
        if (uid == null || uid.isEmpty()) return;
        if (uid.equals(getBiometricUserUid(context))) {
            clearBiometricUser(context);
        }
    }

    public static String getBiometricUserUid(Context context) {
        String uid = prefs(context).getString(KEY_BIOMETRIC_UID, "");
        return uid == null ? "" : uid;
    }

    public static String getBiometricUserEmail(Context context) {
        String email = prefs(context).getString(KEY_BIOMETRIC_EMAIL, "");
        return email == null ? "" : email;
    }

    public static String getBiometricUserName(Context context) {
        String name = prefs(context).getString(KEY_BIOMETRIC_NAME, "");
        return name == null ? "" : name;
    }

    public static boolean hasActiveSession(Context context) {
        if (activeUid != null && !activeUid.isEmpty()) {
            return true;
        }
        SharedPreferences sp = prefs(context);
        if (sp.getBoolean(KEY_GUEST, false)) {
            String savedGuestName = sp.getString(KEY_GUEST_NAME, "Guest");
            activeUid = GUEST_UID;
            activeEmail = "";
            activeName = (savedGuestName == null || savedGuestName.isEmpty()) ? "Guest" : savedGuestName;
            activeGuest = true;
            return true;
        }
        if (sp.getBoolean(KEY_REMEMBER, false)) {
            String savedUid = sp.getString(KEY_UID, "");
            if (savedUid != null && !savedUid.isEmpty()) {
                activeUid = savedUid;
                activeEmail = sp.getString(KEY_EMAIL, "");
                activeName = sp.getString(KEY_NAME, "");
                activeGuest = GUEST_UID.equals(savedUid);
                return true;
            }
        }
        return false;
    }

    public static boolean isGuest(Context context) {
        hasActiveSession(context);
        return activeGuest || GUEST_UID.equals(activeUid);
    }

    public static String getCurrentUserId(Context context) {
        hasActiveSession(context);
        return activeUid;
    }

    public static String getCurrentUserEmail(Context context) {
        hasActiveSession(context);
        return activeEmail == null ? "" : activeEmail;
    }

    public static String getCurrentUserName(Context context) {
        hasActiveSession(context);
        return activeName == null ? "" : activeName;
    }

    public static String getRememberedEmail(Context context) {
        return prefs(context).getString(KEY_REMEMBERED_EMAIL, "");
    }

    public static boolean isRememberMeEnabled(Context context) {
        return prefs(context).getBoolean(KEY_REMEMBER, false);
    }

    public static boolean isAppUnlocked(Context context) {
        if (!UserPreferences.isAppLockEnabled(context) || !AppLockManager.isDeviceAuthAvailable(context)) {
            return true;
        }
        return appUnlockedForProcess;
    }

    public static void markUnlocked() {
        appUnlockedForProcess = true;
    }

    public static void lock() {
        appUnlockedForProcess = false;
        lockGeneration++;
    }

    public static long getLockGeneration() {
        return lockGeneration;
    }

    public static void logout(Context context) {
        activeUid = null;
        activeEmail = null;
        activeName = null;
        activeGuest = false;
        appUnlockedForProcess = false;
        lockGeneration++;
        prefs(context).edit()
                .remove(KEY_UID)
                .remove(KEY_EMAIL)
                .remove(KEY_NAME)
                .putBoolean(KEY_GUEST, false)
                .putBoolean(KEY_REMEMBER, false)
                .apply();
        FirebaseBridge.signOutIfConfigured(context);
    }
}
