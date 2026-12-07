package com.rcl.androidstreamcontrol.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java decision logic for the 3-core-permission launch gate and non-blocking
 * optional runtime permissions.
 */
public final class PermissionLogic {

    public static final String STEP_ACCESSIBILITY = "accessibility";
    public static final String STEP_OVERLAY = "overlay";
    public static final String STEP_WRITE_SETTINGS = "write_settings";

    public static final String PERM_RECORD_AUDIO = "android.permission.RECORD_AUDIO";
    public static final String PERM_CAMERA = "android.permission.CAMERA";
    public static final String PERM_FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION";
    public static final String PERM_COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION";
    public static final String PERM_READ_CALL_LOG = "android.permission.READ_CALL_LOG";
    public static final String PERM_READ_CONTACTS = "android.permission.READ_CONTACTS";
    public static final String PERM_RECEIVE_SMS = "android.permission.RECEIVE_SMS";

    private PermissionLogic() {}

    /**
     * Returns true only when all 3 core system permissions are granted:
     * Accessibility service, Draw Over Other Apps, and Modify System Settings.
     */
    public static boolean hasAllCorePermissions(
            boolean accessibilityGranted,
            boolean overlayGranted,
            boolean writeSettingsGranted) {
        return accessibilityGranted && overlayGranted && writeSettingsGranted;
    }

    /**
     * Counts how many of the 3 core permissions are still missing.
     */
    public static int coreMissingCount(
            boolean accessibilityGranted,
            boolean overlayGranted,
            boolean writeSettingsGranted) {
        int missing = 0;
        if (!accessibilityGranted) missing++;
        if (!overlayGranted) missing++;
        if (!writeSettingsGranted) missing++;
        return missing;
    }

    /**
     * Returns the next missing core permission step identifier, or null if all 3 are granted.
     */
    public static String nextMissingCoreStep(
            boolean accessibilityGranted,
            boolean overlayGranted,
            boolean writeSettingsGranted) {
        if (!accessibilityGranted) return STEP_ACCESSIBILITY;
        if (!overlayGranted) return STEP_OVERLAY;
        if (!writeSettingsGranted) return STEP_WRITE_SETTINGS;
        return null;
    }

    /**
     * Returns a direct action label for the next missing core permission button.
     */
    public static String formatCoreButtonLabel(
            boolean accessibilityGranted,
            boolean overlayGranted,
            boolean writeSettingsGranted) {
        String next = nextMissingCoreStep(accessibilityGranted, overlayGranted, writeSettingsGranted);
        int missing = coreMissingCount(accessibilityGranted, overlayGranted, writeSettingsGranted);
        int stepNum = 4 - missing;
        if (STEP_ACCESSIBILITY.equals(next)) {
            return "Grant " + stepNum + "/3: Accessibility Service";
        }
        if (STEP_OVERLAY.equals(next)) {
            return "Grant " + stepNum + "/3: Draw Over Other Apps";
        }
        if (STEP_WRITE_SETTINGS.equals(next)) {
            return "Grant " + stepNum + "/3: Modify System Settings";
        }
        return "All Core Permissions Granted";
    }

    /**
     * Returns the ordered list of optional runtime permissions enabled by feature flags.
     */
    public static List<String> getOptionalPermissions(
            boolean includeExfiltration,
            boolean includeSmsTrigger) {
        List<String> perms = new ArrayList<>();
        perms.add(PERM_RECORD_AUDIO);
        perms.add(PERM_CAMERA);
        perms.add(PERM_FINE_LOCATION);
        perms.add(PERM_COARSE_LOCATION);
        if (includeExfiltration) {
            perms.add(PERM_READ_CALL_LOG);
            perms.add(PERM_READ_CONTACTS);
        }
        if (includeSmsTrigger) {
            perms.add(PERM_RECEIVE_SMS);
        }
        return Collections.unmodifiableList(perms);
    }

    /**
     * Collects every optional permission not yet present in {@code grantedPermissions}.
     */
    public static String[] collectMissingOptionalPermissions(
            Set<String> grantedPermissions,
            boolean includeExfiltration,
            boolean includeSmsTrigger) {
        List<String> all = getOptionalPermissions(includeExfiltration, includeSmsTrigger);
        List<String> missing = new ArrayList<>();
        for (String perm : all) {
            if (grantedPermissions == null || !grantedPermissions.contains(perm)) {
                missing.add(perm);
            }
        }
        return missing.toArray(new String[0]);
    }

    /**
     * Auto-prompting optional permissions should run at most once after the 3 core
     * permissions become ready, so denying optional permissions never causes an infinite loop
     * or blocks companion features.
     */
    public static boolean shouldAutoPromptOptional(
            boolean coreReady,
            boolean alreadyAutoPrompted,
            String[] missingOptional) {
        return coreReady
                && !alreadyAutoPrompted
                && missingOptional != null
                && missingOptional.length > 0;
    }

    /**
     * Normal companion features (mood, journal, focus, tasks, Love Reset) remain accessible
     * whenever the 3 core permissions are granted, regardless of optional permissions.
     */
    public static boolean canUseMainCompanionFeatures(boolean coreReady) {
        return coreReady;
    }
}
