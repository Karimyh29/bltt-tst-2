package com.karimyh29.bltttst2;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.graphics.Path;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

public class GestureAccessibilityService extends AccessibilityService {

    private static final long DOUBLE_PRESS_DELAY_MS = 500L;
    private static final long SWIPE_DURATION_MS = 300L;

    private static volatile GestureAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int tapCount = 0;
    private boolean isSwiping = false;

    private final Runnable singleTapRunnable = new Runnable() {
        @Override
        public void run() {
            if (tapCount == 1) {
                performSwipeUp();
            }
            tapCount = 0;
        }
    };

    public static boolean isServiceRunning() {
        return instance != null;
    }

    public static boolean performSwipeUpStatic() {
        GestureAccessibilityService s = instance;
        if (s == null) return false;
        return s.performSwipeUp();
    }

    public static boolean performSwipeDownStatic() {
        GestureAccessibilityService s = instance;
        if (s == null) return false;
        return s.performSwipeDown();
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // لا نحتاج أحداث الواجهة، فقط أحداث المفاتيح
    }

    @Override
    public void onInterrupt() {
        handler.removeCallbacks(singleTapRunnable);
        tapCount = 0;
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        if (event == null) return super.onKeyEvent(event);

        // نعمل فقط عندما تكون الشاشة مفتوحة، حتى تعمل السماعة بشكل طبيعي عند إغلاق الشاشة
        if (!isScreenOn()) {
            return super.onKeyEvent(event);
        }

        int keyCode = event.getKeyCode();
        int action = event.getAction();

        if (action != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0) {
            // نتجاهل ACTION_UP والتكرار الطويل
            if (isTargetKey(keyCode)) {
                return true;
            }
            return super.onKeyEvent(event);
        }

        // 1) زر التشغيل/الإيقاف أو زر السماعة العام (الضغطة الواحدة)
        if (keyCode == KeyEvent.KEYCODE_HEADSETHOOK
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY
                || keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE) {

            tapCount++;

            if (tapCount == 1) {
                handler.removeCallbacks(singleTapRunnable);
                handler.postDelayed(singleTapRunnable, DOUBLE_PRESS_DELAY_MS);
            } else if (tapCount >= 2) {
                // ضغطتان متتاليتان خلال 500ms -> سحب لأسفل
                handler.removeCallbacks(singleTapRunnable);
                tapCount = 0;
                performSwipeDown();
            }
            return true; // نستهلك الحدث حتى لا يتوقف/يشغل الموسيقى
        }

        // 2) إذا كانت السماعة مبرمجة لإرسال "المقطع التالي/السابق" عند الضغط المزدوج
        if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT
                || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS
                || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) {

            handler.removeCallbacks(singleTapRunnable);
            tapCount = 0;
            performSwipeDown();
            return true;
        }

        return super.onKeyEvent(event);
    }

    private boolean isTargetKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_HEADSETHOOK
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY
                || keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE
                || keyCode == KeyEvent.KEYCODE_MEDIA_NEXT
                || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS
                || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND;
    }

    private boolean isScreenOn() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm == null) return true;
        return pm.isInteractive();
    }

    // سحب الإصبع من أسفل الشاشة إلى أعلاها (مثل تمرير المحتوى للأعلى)
    private boolean performSwipeUp() {
        if (isSwiping) return false;
        DisplayMetrics dm = getScreenMetrics();
        float x = dm.widthPixels / 2f;
        float startY = dm.heightPixels * 0.75f;
        float endY = dm.heightPixels * 0.25f;
        return dispatchSwipe(x, startY, x, endY);
    }

    // سحب الإصبع من أعلى الشاشة إلى أسفلها (مثل تمرير المحتوى للأسفل)
    private boolean performSwipeDown() {
        if (isSwiping) return false;
        DisplayMetrics dm = getScreenMetrics();
        float x = dm.widthPixels / 2f;
        float startY = dm.heightPixels * 0.25f;
        float endY = dm.heightPixels * 0.75f;
        return dispatchSwipe(x, startY, x, endY);
    }

    private boolean dispatchSwipe(float startX, float startY, float endX, float endY) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false;

        Path path = new Path();
        path.moveTo(startX, startY);
        path.lineTo(endX, endY);

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, SWIPE_DURATION_MS);

        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();

        isSwiping = true;
        vibrateLight();

        boolean dispatched = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                super.onCompleted(gestureDescription);
                isSwiping = false;
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                super.onCancelled(gestureDescription);
                isSwiping = false;
            }
        }, handler);

        if (!dispatched) {
            isSwiping = false;
        }
        return dispatched;
    }

    private DisplayMetrics getScreenMetrics() {
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getRealMetrics(dm);
        }
        return dm;
    }

    private void vibrateLight() {
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            v.vibrate(VibrationEffect.createOneShot(20, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            v.vibrate(20);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(singleTapRunnable);
        if (instance == this) {
            instance = null;
        }
    }
}