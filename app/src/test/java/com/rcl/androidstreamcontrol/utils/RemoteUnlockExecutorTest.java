package com.rcl.androidstreamcontrol.utils;

import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RemoteUnlockExecutorTest {

    @Test
    public void nullOrEmptyCalibrationReturnsHelpfulError() {
        assertTrue(RemoteUnlockExecutor.summarizeCalibrationError(null).contains("Love Reset"));
        assertTrue(RemoteUnlockExecutor.summarizeCalibrationError("   ").contains("Love Reset"));
        assertTrue(RemoteUnlockExecutor.summarizeCalibrationError("[]").contains("Love Reset"));
    }

    @Test
    public void malformedOrIncompleteCalibrationReturnsError() {
        assertNotNull(RemoteUnlockExecutor.summarizeCalibrationError("not-json"));
        assertNotNull(RemoteUnlockExecutor.summarizeCalibrationError("[{\"digit\":0,\"x\":120}]"));
    }

    @Test
    public void validCalibrationArrayPassesValidation() {
        String valid = "[{\"digit\":0,\"x\":180.5,\"y\":920.0},{\"digit\":1,\"x\":360.0,\"y\":920.0}]";
        assertNull(RemoteUnlockExecutor.summarizeCalibrationError(valid));
    }
}
