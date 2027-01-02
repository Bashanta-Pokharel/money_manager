package com.example.moneymanager;

import android.content.Context;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Safe bridge to Firebase Auth & Cloud Firestore.
 * Automatically activates when google-services.json has been provided; otherwise stays cleanly disabled
 * so offline PBKDF2 authentication and local SQLite ledger work reliably without runtime errors.
 */
public final class FirebaseBridge {
    private FirebaseBridge() {}

    public static boolean isConfigured(Context context) {
        try {
            Context appContext = context.getApplicationContext();
            if (!FirebaseApp.getApps(appContext).isEmpty()) {
                return true;
            }
            int resId = appContext.getResources().getIdentifier("google_app_id", "string", appContext.getPackageName());
            if (resId == 0) {
                return false;
            }
            return FirebaseApp.initializeApp(appContext) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static FirebaseAuth auth(Context context) {
        if (!isConfigured(context)) return null;
        return FirebaseAuth.getInstance();
    }

    public static FirebaseFirestore firestore(Context context) {
        if (!isConfigured(context)) return null;
        return FirebaseFirestore.getInstance();
    }

    public static void signOutIfConfigured(Context context) {
        try {
            FirebaseAuth auth = auth(context);
            if (auth != null) {
                auth.signOut();
            }
        } catch (Throwable ignored) {}
    }
}
