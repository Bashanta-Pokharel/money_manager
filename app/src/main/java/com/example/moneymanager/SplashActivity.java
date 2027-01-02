package com.example.moneymanager;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

public class SplashActivity extends BaseActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable open = () -> {
        if (!isFinishing()) {
            boolean active = SessionManager.hasActiveSession(this);
            Intent intent = new Intent(this, active ? MainActivity.class : LoginActivity.class);
            if (!active) {
                intent.putExtra(LoginActivity.EXTRA_FROM_SPLASH, true);
            }
            startActivity(intent);
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_splash);
        fitSystemBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.postDelayed(open, 550);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(open);
        super.onPause();
    }
}
