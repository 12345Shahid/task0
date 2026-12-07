package com.rcl.androidstreamcontrol.utils;

import org.junit.Test;

import static org.junit.Assert.*;

public class PanicProtocolLogicTest {

    @Test
    public void triggersOnlyWhenLiveStreamingAndManualTouchOutsideRemoteWindow() {
        // Live streaming + manual touch after remote grace period -> TRIGGER
        assertTrue(PanicProtocolLogic.shouldTriggerOnPhysicalTouch(
                true, false, false, false, 2500L));

        // Not live streaming -> NEVER trigger
        assertFalse(PanicProtocolLogic.shouldTriggerOnPhysicalTouch(
                false, false, false, false, 5000L));

        // Waiting for MediaProjection permission -> NEVER trigger
        assertFalse(PanicProtocolLogic.shouldTriggerOnPhysicalTouch(
                true, true, false, false, 5000L));

        // Remote unlock in progress -> NEVER trigger
        assertFalse(PanicProtocolLogic.shouldTriggerOnPhysicalTouch(
                true, false, true, false, 5000L));

        // Panic already running -> no duplicate trigger
        assertFalse(PanicProtocolLogic.shouldTriggerOnPhysicalTouch(
                true, false, false, true, 5000L));

        // Recent remote dashboard tap/swipe -> NEVER trigger
        assertFalse(PanicProtocolLogic.shouldTriggerOnPhysicalTouch(
                true, false, false, false, 400L));
        assertFalse(PanicProtocolLogic.shouldTriggerOnPhysicalTouch(
                true, false, false, false, 1800L));
    }
}
