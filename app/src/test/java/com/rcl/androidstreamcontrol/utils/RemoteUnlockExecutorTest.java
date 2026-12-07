package com.rcl.androidstreamcontrol.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RemoteUnlockExecutorTest {

    @Test
    public void unlockPollRetriesDuringDismissalThenSucceeds() {
        assertEquals(RemoteUnlockExecutor.VERIFY_RETRY,
                RemoteUnlockExecutor.evaluateUnlockPoll(true, 0, 8));
        assertEquals(RemoteUnlockExecutor.VERIFY_RETRY,
                RemoteUnlockExecutor.evaluateUnlockPoll(true, 7, 8));
        assertEquals(RemoteUnlockExecutor.VERIFY_SUCCESS,
                RemoteUnlockExecutor.evaluateUnlockPoll(false, 2, 8));
        assertEquals(RemoteUnlockExecutor.VERIFY_FAILED,
                RemoteUnlockExecutor.evaluateUnlockPoll(true, 8, 8));
    }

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
