package com.example.moneymanager;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

/**
 * Handles biometric and device credential (PIN/pattern/password) app lock and quick sign-in.
 */
public final class AppLockManager {
    private static final int AUTHENTICATORS =
            BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.BIOMETRIC_WEAK
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL;

    private static volatile boolean promptInFlight = false;
    private static volatile boolean suppressNextBackgroundLock = false;

    public interface Callback {
        void onSuccess();
        void onFailure(String message);
    }

    private AppLockManager() {}

    public static boolean isDeviceAuthAvailable(Context context) {
        int result = BiometricManager.from(context).canAuthenticate(AUTHENTICATORS);
        return result == BiometricManager.BIOMETRIC_SUCCESS;
    }

    public static boolean isPromptInFlight() {
        return promptInFlight;
    }

    public static void suppressNextBackgroundLock() {
        suppressNextBackgroundLock = true;
    }

    public static void clearSuppressedBackgroundLock() {
        suppressNextBackgroundLock = false;
    }

    public static boolean consumeSuppressedBackgroundLock() {
        boolean was = suppressNextBackgroundLock;
        suppressNextBackgroundLock = false;
        return was;
    }

    public static boolean isCanceledError(int errorCode) {
        return errorCode == BiometricPrompt.ERROR_USER_CANCELED
                || errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON
                || errorCode == BiometricPrompt.ERROR_CANCELED;
    }

    public static void authenticate(
            @NonNull FragmentActivity activity,
            @NonNull String title,
            @NonNull String subtitle,
            @NonNull Callback callback) {
        if (!isDeviceAuthAvailable(activity)) {
            callback.onFailure("Set up a fingerprint, face unlock, or screen lock on this device first.");
            return;
        }
        promptInFlight = true;
        BiometricPrompt prompt = new BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(activity),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        promptInFlight = false;
                        super.onAuthenticationSucceeded(result);
                        callback.onSuccess();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        promptInFlight = false;
                        super.onAuthenticationError(errorCode, errString);
                        String msg = isCanceledError(errorCode)
                                ? "Biometric verification canceled."
                                : errString.toString();
                        callback.onFailure(msg);
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                    }
                }
        );
        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(AUTHENTICATORS)
                .build();
        try {
            prompt.authenticate(info);
        } catch (RuntimeException e) {
            promptInFlight = false;
            callback.onFailure("Unable to open biometric prompt on this device.");
        }
    }
}
