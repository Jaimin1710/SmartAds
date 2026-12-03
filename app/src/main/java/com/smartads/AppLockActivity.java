package com.smartads;

import android.os.Bundle;
import android.widget.Button;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import Helpers.LaunchRouteHelper;
import Helpers.SessionManager;

/**
 * Sample AppLock gate screen checked by LaunchRouteHelper before entering MainActivity.
 */
public class AppLockActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_applock);

        Button btnUnlock = findViewById(R.id.btn_unlock);
        btnUnlock.setOnClickListener(v -> {
            SessionManager.putBoolean(this, SessionManager.KEY_APP_LOCK_UNLOCKED, true);
            LaunchRouteHelper.navigateToNextScreen(this, false);
        });
    }
}
