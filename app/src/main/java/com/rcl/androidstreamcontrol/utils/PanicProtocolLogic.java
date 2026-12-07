package com.rcl.androidstreamcontrol.utils;

/**
 * Pure guard logic ensuring Panic Protocol ONLY activates when live streaming
 * is actively running and someone physically touches the phone screen (never
 * on screen-on events, never during remote commands, and never after unlock).
 */
public final class PanicProtocolLogic {

    public static final long REMOTE_COMMAND_GRACE_MS = 1800L;

    private PanicProtocolLogic() {}

    public static boolean shouldTriggerOnPhysicalTouch(
            boolean isLiveStreamingActive,
            boolean isExpectingMediaProjection,
            boolean isRemoteUnlockInProgress,
            boolean isPanicAlreadyInProgress,
            long elapsedSinceRemoteCommandMs) {
        if (!isLiveStreamingActive) return false;
        if (isExpectingMediaProjection) return false;
        if (isRemoteUnlockInProgress) return false;
        if (isPanicAlreadyInProgress) return false;
        return elapsedSinceRemoteCommandMs > REMOTE_COMMAND_GRACE_MS;
    }
}
