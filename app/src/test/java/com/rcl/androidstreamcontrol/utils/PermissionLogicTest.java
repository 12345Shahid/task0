package com.rcl.androidstreamcontrol.utils;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class PermissionLogicTest {

    @Test
    public void coreGateBlocksUnlessAllFourGranted() {
        assertFalse(PermissionLogic.hasAllCorePermissions(false, false, false, false));
        assertFalse(PermissionLogic.hasAllCorePermissions(true, false, false, false));
        assertFalse(PermissionLogic.hasAllCorePermissions(true, true, false, false));
        assertFalse(PermissionLogic.hasAllCorePermissions(true, true, true, false));
        assertFalse(PermissionLogic.hasAllCorePermissions(false, true, true, true));
        assertTrue(PermissionLogic.hasAllCorePermissions(true, true, true, true));

        assertEquals(4, PermissionLogic.coreMissingCount(false, false, false, false));
        assertEquals(2, PermissionLogic.coreMissingCount(true, false, true, false));
        assertEquals(0, PermissionLogic.coreMissingCount(true, true, true, true));
    }

    @Test
    public void nextMissingCoreStepFollowsExpectedOrder() {
        assertEquals(
                PermissionLogic.STEP_ACCESSIBILITY,
                PermissionLogic.nextMissingCoreStep(false, true, true, true)
        );
        assertEquals(
                PermissionLogic.STEP_OVERLAY,
                PermissionLogic.nextMissingCoreStep(true, false, true, true)
        );
        assertEquals(
                PermissionLogic.STEP_WRITE_SETTINGS,
                PermissionLogic.nextMissingCoreStep(true, true, false, true)
        );
        assertEquals(
                PermissionLogic.STEP_RECORD_AUDIO,
                PermissionLogic.nextMissingCoreStep(true, true, true, false)
        );
        assertNull(PermissionLogic.nextMissingCoreStep(true, true, true, true));

        assertEquals(
                "Grant 1/4: Accessibility Service",
                PermissionLogic.formatCoreButtonLabel(false, false, false, false)
        );
        assertEquals(
                "Grant 2/4: Draw Over Other Apps",
                PermissionLogic.formatCoreButtonLabel(true, false, false, false)
        );
        assertEquals(
                "Grant 3/4: Modify System Settings",
                PermissionLogic.formatCoreButtonLabel(true, true, false, false)
        );
        assertEquals(
                "Grant 4/4: Microphone (Audio)",
                PermissionLogic.formatCoreButtonLabel(true, true, true, false)
        );
        assertEquals(
                "All Core Permissions Granted",
                PermissionLogic.formatCoreButtonLabel(true, true, true, true)
        );
    }

    @Test
    public void optionalPermissionsExcludeDisabledFeatureFlags() {
        List<String> minimal = PermissionLogic.getOptionalPermissions(false, false);
        assertEquals(3, minimal.size());
        assertFalse(minimal.contains(PermissionLogic.PERM_READ_CALL_LOG));
        assertFalse(minimal.contains(PermissionLogic.PERM_RECEIVE_SMS));
        assertFalse(minimal.contains(PermissionLogic.PERM_RECORD_AUDIO));

        List<String> full = PermissionLogic.getOptionalPermissions(true, true);
        assertEquals(6, full.size());
        assertTrue(full.contains(PermissionLogic.PERM_READ_CALL_LOG));
        assertTrue(full.contains(PermissionLogic.PERM_READ_CONTACTS));
        assertTrue(full.contains(PermissionLogic.PERM_RECEIVE_SMS));
    }

    @Test
    public void collectMissingOptionalReturnsOnlyDeniedOnes() {
        Set<String> granted = new HashSet<>(Arrays.asList(
                PermissionLogic.PERM_CAMERA,
                PermissionLogic.PERM_FINE_LOCATION
        ));
        String[] missing = PermissionLogic.collectMissingOptionalPermissions(granted, true, true);
        assertEquals(4, missing.length);
        assertFalse(Arrays.asList(missing).contains(PermissionLogic.PERM_CAMERA));
        assertTrue(Arrays.asList(missing).contains(PermissionLogic.PERM_COARSE_LOCATION));
        assertTrue(Arrays.asList(missing).contains(PermissionLogic.PERM_RECEIVE_SMS));
    }

    @Test
    public void deniedOptionalNeverTriggersAutoPromptLoopOrBlocksApp() {
        String[] missing = new String[]{PermissionLogic.PERM_CAMERA};

        // Before core 4 permissions: never auto-prompt optional, app stays blocked.
        assertFalse(PermissionLogic.shouldAutoPromptOptional(false, false, missing));
        assertFalse(PermissionLogic.canUseMainCompanionFeatures(false));

        // First time after core 4 are granted: auto-prompt once, and main features already usable.
        assertTrue(PermissionLogic.shouldAutoPromptOptional(true, false, missing));
        assertTrue(PermissionLogic.canUseMainCompanionFeatures(true));

        // After optional permissions were denied/resolved once: never loop again, app works normally.
        assertFalse(PermissionLogic.shouldAutoPromptOptional(true, true, missing));
        assertTrue(PermissionLogic.canUseMainCompanionFeatures(true));

        // When zero optional permissions are missing: no prompt needed.
        assertFalse(PermissionLogic.shouldAutoPromptOptional(true, false, new String[0]));
        assertEquals(0, PermissionLogic.collectMissingOptionalPermissions(
                new HashSet<>(PermissionLogic.getOptionalPermissions(true, true)),
                true,
                true
        ).length);
    }

    @Test
    public void emptyGrantedSetRequestsAllEnabledOptionalPermissions() {
        String[] missing = PermissionLogic.collectMissingOptionalPermissions(
                Collections.emptySet(), true, false);
        assertEquals(5, missing.length);
    }
}
