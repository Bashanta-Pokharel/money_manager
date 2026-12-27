package com.example.moneymanager;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

public class SplashActivity extends BaseActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable open = () -> {
        if (!isFinishing()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
        }
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_splash);
        fitSystemBars();
    }
    @Override protected void onResume() { super.onResume(); handler.postDelayed(open, 650); }
    @Override protected void onPause() { handler.removeCallbacks(open); super.onPause(); }
}
