package com.rcl.androidstreamcontrol.utils;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.util.Log;

import com.rcl.androidstreamcontrol.service.ControlService;
import com.rcl.androidstreamcontrol.webrtc.AgoraManager;

import org.json.JSONArray;
import org.json.JSONObject;

public class RemoteUnlockExecutor {

    private static final String TAG = "RemoteUnlockExecutor";
    private static final int TAP_DELAY_MS = 320;
    private static final int WAKE_POLL_INTERVAL_MS = 350;
    private static final int WAKE_POLL_MAX_ATTEMPTS = 5;
    private static final int WAKE_TO_SWIPE_SETTLE_MS = 800;
    private static final int INTERACTIVE_SWIPE_DELAY_MS = 150;
    private static final int SWIPE_SETTLE_MS = 650;
    private static final int POST_UNLOCK_VERIFY_MS = 550;
    private static final int UNLOCK_POLL_INTERVAL_MS = 350;
    private static final int UNLOCK_POLL_MAX_ATTEMPTS = 8;

    public static final String VERIFY_SUCCESS = "success";
    public static final String VERIFY_RETRY = "retry";
    public static final String VERIFY_FAILED = "failed";

    public interface UnlockCallback {
        void onResult(boolean success, String message);
    }

    /**
     * Backward-compatible entrypoint; ignores failure details.
     */
    public static void executeStoredUnlock(Context context, Runnable callback) {
        executeStoredUnlock(context, (success, message) -> {
            if (callback != null) {
                callback.run();
            }
        });
    }

    /**
     * Replays the stored PIN using the saved coordinates and always invokes callback with the outcome:
     * 1. Verifies saved calibration coordinates and active AccessibilityService.
     * 2. If device is already unlocked, reports success immediately without blind screen taps.
     * 3. Wakes display if sleeping (polling until interactive + 800ms settle for FalsingManager).
     * 4. Dispatches v63 curved 72% upward swipe to open PIN pad, then replays taps.
     * 5. Checks KeyguardManager after completion to verify actual unlock state.
     */
    public static void executeStoredUnlock(Context context, UnlockCallback callback) {
        final Context appCtx = context.getApplicationContext();
        final Handler handler = new Handler(Looper.getMainLooper());

        JSONArray pinSequence = UnlockCoordinateStore.loadCoordinates(appCtx);
        if (pinSequence == null || pinSequence.length() == 0) {
            Log.e(TAG, "No calibration data found. Cannot unlock remotely.");
            notifyResult(callback, false, "No saved PIN calibration found — tap Love Reset on the phone first.");
            return;
        }

        ControlService cs = ControlService.getSharedInstance();
        if (cs == null) {
            Log.e(TAG, "ControlService is not active. Cannot unlock remotely.");
            notifyResult(callback, false, "Accessibility Service (OpenApp) is not running on the phone.");
            return;
        }

        KeyguardManager km = (KeyguardManager) appCtx.getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null && !km.isKeyguardLocked()) {
            Log.d(TAG, "Device is already unlocked.");
            notifyResult(callback, true, "Device is already unlocked.");
            return;
        }

        AgoraManager.isRemoteUnlockInProgress = true;
        ControlService.stampDashboardCommand();

        boolean needWake = false;
        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        try {
            if (pm != null && !pm.isInteractive()) {
                @SuppressWarnings("deprecation")
                PowerManager.WakeLock wakeLock = pm.newWakeLock(
                        PowerManager.SCREEN_DIM_WAKE_LOCK |
                        PowerManager.ACQUIRE_CAUSES_WAKEUP |
                        PowerManager.ON_AFTER_RELEASE,
                        "AuraApp:RemoteUnlockWake"
                );
                wakeLock.acquire(15000);
                needWake = true;
                Log.d(TAG, "Acquired WakeLock to wake display for AUTO_UNLOCK");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error waking screen", e);
        }

        if (needWake) {
            waitForScreenInteractiveThenSwipe(appCtx, pinSequence, handler, callback, 0);
        } else {
            handler.postDelayed(
                    () -> dispatchSwipeAndReplay(appCtx, pinSequence, handler, callback),
                    INTERACTIVE_SWIPE_DELAY_MS
            );
        }
    }

    private static void waitForScreenInteractiveThenSwipe(
            Context appCtx,
            JSONArray pinSequence,
            Handler handler,
            UnlockCallback callback,
            int attempt
    ) {
        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        boolean isInteractive = (pm == null || pm.isInteractive());
        if (isInteractive || attempt >= WAKE_POLL_MAX_ATTEMPTS) {
            Log.d(TAG, "Display interactive=" + isInteractive + " (attempt " + attempt + "); settling " + WAKE_TO_SWIPE_SETTLE_MS + "ms");
            handler.postDelayed(
                    () -> dispatchSwipeAndReplay(appCtx, pinSequence, handler, callback),
                    WAKE_TO_SWIPE_SETTLE_MS
            );
            return;
        }
        handler.postDelayed(
                () -> waitForScreenInteractiveThenSwipe(appCtx, pinSequence, handler, callback, attempt + 1),
                WAKE_POLL_INTERVAL_MS
        );
    }

    private static void dispatchSwipeAndReplay(
            Context appCtx,
            JSONArray pinSequence,
            Handler handler,
            UnlockCallback callback
    ) {
        ControlService.stampDashboardCommand();
        ControlService cs = ControlService.getSharedInstance();
        if (cs == null) {
            AgoraManager.isRemoteUnlockInProgress = false;
            notifyResult(callback, false, "Accessibility Service disconnected before swipe.");
            return;
        }

        DisplayMetrics dm = appCtx.getResources().getDisplayMetrics();
        float startX = dm.widthPixels * 0.5f;
        float startY = dm.heightPixels * 0.86f;
        float endX = dm.widthPixels * 0.5f;
        float endY = dm.heightPixels * 0.14f;
        cs.performSwipe(startX, startY, endX, endY, 210);
        Log.d(TAG, "Dispatched 72% curved swipe-up gesture to reveal PIN keypad");

        handler.postDelayed(() -> replayCoordinates(appCtx, pinSequence, handler, () ->
                verifyUnlockedWithPolling(appCtx, pinSequence, handler, callback, 0)
        ), SWIPE_SETTLE_MS);
    }

    /**
     * Pure decision helper for polling Keyguard dismissal after PIN replay.
     */
    public static String evaluateUnlockPoll(boolean keyguardLocked, int attempt, int maxAttempts) {
        if (!keyguardLocked) {
            return VERIFY_SUCCESS;
        }
        return (attempt < maxAttempts) ? VERIFY_RETRY : VERIFY_FAILED;
    }

    private static void verifyUnlockedWithPolling(
            Context appCtx,
            JSONArray pinSequence,
            Handler handler,
            UnlockCallback callback,
            int attempt
    ) {
        ControlService.stampDashboardCommand();
        KeyguardManager km = (KeyguardManager) appCtx.getSystemService(Context.KEYGUARD_SERVICE);
        boolean keyguardLocked = (km != null && km.isKeyguardLocked());
        String decision = evaluateUnlockPoll(keyguardLocked, attempt, UNLOCK_POLL_MAX_ATTEMPTS);

        if (VERIFY_SUCCESS.equals(decision)) {
            AgoraManager.isRemoteUnlockInProgress = false;
            notifyResult(callback, true, "Remote Unlock succeeded! Device unlocked (" + pinSequence.length() + " taps).");
        } else if (VERIFY_RETRY.equals(decision)) {
            handler.postDelayed(
                    () -> verifyUnlockedWithPolling(appCtx, pinSequence, handler, callback, attempt + 1),
                    UNLOCK_POLL_INTERVAL_MS
            );
        } else {
            AgoraManager.isRemoteUnlockInProgress = false;
            notifyResult(callback, false, "Replayed " + pinSequence.length() + " PIN taps, but lockscreen is still active. Re-calibrate via Love Reset if keypad layout changed.");
        }
    }

    /**
     * Replays stored PIN taps directly without waking or swiping up.
     * Used right after calibration when the user's PIN keypad is already open on screen.
     */
    public static void executePinTapsOnly(Context context, Runnable callback) {
        JSONArray pinSequence = UnlockCoordinateStore.loadCoordinates(context);
        if (pinSequence == null || pinSequence.length() == 0) {
            Log.e(TAG, "No calibration data found.");
            return;
        }
        replayCoordinates(context.getApplicationContext(), pinSequence, new Handler(Looper.getMainLooper()), callback);
    }

    private static void replayCoordinates(Context appCtx, JSONArray pinSequence, Handler handler, Runnable onFinished) {
        Log.d(TAG, "Starting unlock tap replay. " + pinSequence.length() + " taps to replay.");
        for (int i = 0; i < pinSequence.length(); i++) {
            final int index = i;
            handler.postDelayed(() -> {
                ControlService.stampDashboardCommand();
                try {
                    JSONObject entry = pinSequence.getJSONObject(index);
                    float absX = (float) entry.getDouble("x");
                    float absY = (float) entry.getDouble("y");

                    ControlService activeCs = ControlService.getSharedInstance();
                    if (activeCs != null) {
                        activeCs.performAbsoluteTap(absX, absY);
                        Log.d(TAG, "Replayed tap " + (index + 1) + " at (" + absX + ", " + absY + ")");
                    } else {
                        Log.e(TAG, "ControlService not running! Cannot tap.");
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error replaying tap " + index, e);
                }

                if (index == pinSequence.length() - 1) {
                    handler.postDelayed(() -> {
                        Log.d(TAG, "Remote unlock tap replay completed.");
                        if (onFinished != null) onFinished.run();
                    }, POST_UNLOCK_VERIFY_MS);
                }
            }, (long) index * TAP_DELAY_MS);
        }
    }

    private static void notifyResult(UnlockCallback callback, boolean success, String message) {
        if (callback != null) {
            callback.onResult(success, message);
        }
    }

    /**
     * Pure helper for unit tests: validates and summarizes stored calibration JSON array using Gson.
     */
    public static String summarizeCalibrationError(String jsonStr) {
        if (jsonStr == null || jsonStr.trim().isEmpty()) {
            return "No saved PIN calibration found — tap Love Reset on the phone first.";
        }
        try {
            com.google.gson.JsonElement root = com.google.gson.JsonParser.parseString(jsonStr);
            if (!root.isJsonArray()) {
                return "Saved PIN calibration is unreadable — tap Love Reset again.";
            }
            com.google.gson.JsonArray arr = root.getAsJsonArray();
            if (arr.size() == 0) {
                return "No saved PIN calibration found — tap Love Reset on the phone first.";
            }
            for (com.google.gson.JsonElement el : arr) {
                if (!el.isJsonObject()) {
                    return "Saved PIN calibration data is incomplete — tap Love Reset again.";
                }
                com.google.gson.JsonObject o = el.getAsJsonObject();
                if (!o.has("x") || !o.has("y")) {
                    return "Saved PIN calibration data is incomplete — tap Love Reset again.";
                }
            }
            return null;
        } catch (Exception e) {
            return "Saved PIN calibration is unreadable — tap Love Reset again.";
        }
    }

    /**
     * Quick check — returns true if the device has stored unlock coordinates.
     */
    public static boolean isReady(Context context) {
        return UnlockCoordinateStore.isCalibrated(context);
    }
}
