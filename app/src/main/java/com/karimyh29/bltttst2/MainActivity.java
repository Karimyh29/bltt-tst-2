package com.karimyh29.bltttst2;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_BLUETOOTH_CONNECT = 2001;

    private View statusDot;
    private TextView tvStatus;
    private MaterialButton btnOpenSettings;
    private MaterialButton btnTestUp;
    private MaterialButton btnTestDown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // فرض الوضع الداكن دائماً ليتناسق مع التصميم
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusDot = findViewById(R.id.statusDot);
        tvStatus = findViewById(R.id.tvStatus);
        btnOpenSettings = findViewById(R.id.btnOpenSettings);
        btnTestUp = findViewById(R.id.btnTestUp);
        btnTestDown = findViewById(R.id.btnTestDown);

        // طلب إذن البلوتوث لأندرويد 12 وما فوق
        requestBluetoothPermissionIfNeeded();

        // زر فتح إعدادات إمكانية الوصول
        btnOpenSettings.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            Toast.makeText(this, "فعّل خدمة: تحكم بإيماءات السماعة", Toast.LENGTH_LONG).show();
        });

        // زر تجربة السحب للأعلى
        btnTestUp.setOnClickListener(v -> triggerTestSwipe(true));

        // زر تجربة السحب للأسفل
        btnTestDown.setOnClickListener(v -> triggerTestSwipe(false));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshServiceStatus();
    }

    private void refreshServiceStatus() {
        boolean enabled = isAccessibilityServiceEnabled();
        boolean running = GestureAccessibilityService.isServiceRunning();

        if (enabled && running) {
            tvStatus.setText(R.string.status_enabled);
            setStatusDotColor(0xFF00D2A0); // أخضر/تركوازي
        } else {
            tvStatus.setText(R.string.status_disabled);
            setStatusDotColor(0xFFFF5C7A); // أحمر وردي
        }
    }

    private void setStatusDotColor(int color) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        statusDot.setBackground(dot);
    }

    private boolean isAccessibilityServiceEnabled() {
        String expectedService = getPackageName() + "/" + GestureAccessibilityService.class.getName();
        String enabledServices = Settings.Secure.getString(
                getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );

        if (TextUtils.isEmpty(enabledServices)) {
            return false;
        }

        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabledServices);

        while (splitter.hasNext()) {
            String component = splitter.next();
            ComponentName cn = ComponentName.unflattenFromString(component);
            if (cn != null) {
                if (cn.getPackageName().equals(getPackageName())
                        && cn.getClassName().equals(GestureAccessibilityService.class.getName())) {
                    return true;
                }
            } else if (component.equalsIgnoreCase(expectedService)) {
                return true;
            }
        }
        return false;
    }

    private void triggerTestSwipe(boolean up) {
        if (!isAccessibilityServiceEnabled() || !GestureAccessibilityService.isServiceRunning()) {
            Toast.makeText(this, R.string.toast_not_enabled, Toast.LENGTH_SHORT).show();
            return;
        }

        boolean done;
        if (up) {
            done = GestureAccessibilityService.performSwipeUpStatic();
        } else {
            done = GestureAccessibilityService.performSwipeDownStatic();
        }

        if (done) {
            Toast.makeText(this, R.string.toast_gesture_triggered, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.toast_not_enabled, Toast.LENGTH_SHORT).show();
        }
    }

    private void requestBluetoothPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.BLUETOOTH_CONNECT},
                        REQ_BLUETOOTH_CONNECT
                );
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_BLUETOOTH_CONNECT) {
            // لا يمنع التطبيق من العمل حتى لو رُفض الإذن، الخدمة تلتقط أحداث المفاتيح عبر إمكانية الوصول
        }
    }
}