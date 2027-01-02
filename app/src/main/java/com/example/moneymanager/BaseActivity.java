package com.example.moneymanager;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public abstract class BaseActivity extends AppCompatActivity {
    private static int startedCount = 0;
    private boolean secondaryPromptActive = false;
    private long lastSecondaryLockGen = -1L;

    @Override
    protected void onCreate(Bundle state) {
        int mode = UserPreferences.themeMode(this);
        AppCompatDelegate.setDefaultNightMode(mode);
        super.onCreate(state);
    }

    @Override
    protected void onStart() {
        super.onStart();
        startedCount++;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (requiresSecondaryLockGate()) {
            if (!SessionManager.hasActiveSession(this)) {
                Intent intent = new Intent(this, LoginActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
                return;
            }
            if (!SessionManager.isAppUnlocked(this)) {
                setContentVisible(false);
                long gen = SessionManager.getLockGeneration();
                if (!secondaryPromptActive && lastSecondaryLockGen != gen) {
                    lastSecondaryLockGen = gen;
                    promptSecondaryUnlock();
                }
            } else {
                lastSecondaryLockGen = -1L;
                setContentVisible(true);
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        startedCount = Math.max(0, startedCount - 1);
        if (startedCount == 0
                && !isChangingConfigurations()
                && !AppLockManager.isPromptInFlight()
                && !AppLockManager.consumeSuppressedBackgroundLock()) {
            if (SessionManager.hasActiveSession(this) && UserPreferences.isAppLockEnabled(this)) {
                SessionManager.lock();
            }
        }
    }

    private boolean requiresSecondaryLockGate() {
        return !(this instanceof MainActivity)
                && !(this instanceof LoginActivity)
                && !(this instanceof SignupActivity)
                && !(this instanceof SplashActivity);
    }

    private void setContentVisible(boolean visible) {
        ViewGroup content = findViewById(android.R.id.content);
        if (content != null && content.getChildCount() > 0) {
            content.getChildAt(0).setVisibility(visible ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private void promptSecondaryUnlock() {
        secondaryPromptActive = true;
        AppLockManager.authenticate(
                this,
                "Unlock Money Manager",
                "Verify your identity to continue",
                new AppLockManager.Callback() {
                    @Override
                    public void onSuccess() {
                        secondaryPromptActive = false;
                        lastSecondaryLockGen = -1L;
                        SessionManager.markUnlocked();
                        setContentVisible(true);
                    }

                    @Override
                    public void onFailure(String message) {
                        secondaryPromptActive = false;
                        if (isFinishing() || isDestroyed()) return;
                        new AlertDialog.Builder(BaseActivity.this)
                                .setTitle("Money Manager Locked")
                                .setMessage(message)
                                .setCancelable(false)
                                .setPositiveButton("Unlock", (d, w) -> promptSecondaryUnlock())
                                .setNegativeButton("Close screen", (d, w) -> finish())
                                .show();
                    }
                });
    }

    protected void fitSystemBars() {
        View root = findViewById(android.R.id.content);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }
}
