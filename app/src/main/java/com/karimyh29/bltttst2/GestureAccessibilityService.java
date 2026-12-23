package com.karimyh29.bltttst2;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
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

    private MediaSession mediaSession;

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
        setupMediaSession();
    }

    private void setupMediaSession() {
        if (mediaSession != null) return;

        mediaSession = new MediaSession(this, "BlttTst2MediaSession");
        mediaSession.setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS |
                MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
        );

        mediaSession.setCallback(new MediaSession.Callback() {
            @Override
            public boolean onMediaButtonEvent(Intent mediaButtonIntent) {
                if (mediaButtonIntent == null) {
                    return super.onMediaButtonEvent(mediaButtonIntent);
                }
                KeyEvent event = mediaButtonIntent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                if (event != null && handleKeyEventInternal(event)) {
                    return true;
                }
                return super.onMediaButtonEvent(mediaButtonIntent);
            }
        });

        Intent mediaButtonIntent = new Intent(Intent.ACTION_MEDIA_BUTTON);
        mediaButtonIntent.setClass(this, GestureAccessibilityService.class);
        PendingIntent pendingIntent = PendingIntent.getService(
                this,
                0,
                mediaButtonIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        mediaSession.setMediaButtonReceiver(pendingIntent);

        PlaybackState state = new PlaybackState.Builder()
                .setActions(
                        PlaybackState.ACTION_PLAY |
                        PlaybackState.ACTION_PAUSE |
                        PlaybackState.ACTION_PLAY_PAUSE |
                        PlaybackState.ACTION_SKIP_TO_NEXT |
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS
                )
                .setState(PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .build();
        mediaSession.setPlaybackState(state);
        mediaSession.setActive(true);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // لا نحتاج أحداث الواجهة
    }

    @Override
    public void onInterrupt() {
        handler.removeCallbacks(singleTapRunnable);
        tapCount = 0;
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        // احتياطي لأي أزرار هاردوير تصل عبر إمكانية الوصول
        if (handleKeyEventInternal(event)) {
            return true;
        }
        return super.onKeyEvent(event);
    }

    private boolean handleKeyEventInternal(KeyEvent event) {
        if (event == null) return false;

        int keyCode = event.getKeyCode();
        if (!isTargetKey(keyCode)) {
            return false;
        }

        // نتجاهل عندما تكون الشاشة مغلقة حتى تعمل السماعة بشكل طبيعي
        if (!isScreenOn()) {
            return false;
        }

        int action = event.getAction();
        if (action != KeyEvent.ACTION_DOWN || event.getRepeatCount() > 0) {
            // نستهلك ACTION_UP والتكرار حتى لا تصل لأي تطبيق آخر
            return true;
        }

        // 1) الضغطة الواحدة / المزدوجة عبر زر Play/Pause
        if (keyCode == KeyEvent.KEYCODE_HEADSETHOOK
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY
                || keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE) {

            tapCount++;

            if (tapCount == 1) {
                handler.removeCallbacks(singleTapRunnable);
                handler.postDelayed(singleTapRunnable, DOUBLE_PRESS_DELAY_MS);
            } else if (tapCount >= 2) {
                handler.removeCallbacks(singleTapRunnable);
                tapCount = 0;
                performSwipeDown();
            }
            return true;
        }

        // 2) إذا أرسلت السماعة أمر "المقطع التالي/السابق" مباشرة عند الضغط المزدوج
        if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT
                || keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS
                || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) {

            handler.removeCallbacks(singleTapRunnable);
            tapCount = 0;
            performSwipeDown();
            return true;
        }

        return false;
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

    private boolean performSwipeUp() {
        if (isSwiping) return false;
        DisplayMetrics dm = getScreenMetrics();
        float x = dm.widthPixels / 2f;
        float startY = dm.heightPixels * 0.75f;
        float endY = dm.heightPixels * 0.25f;
        return dispatchSwipe(x, startY, x, endY);
    }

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
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
            mediaSession = null;
        }
        if (instance == this) {
            instance = null;
        }
    }
}