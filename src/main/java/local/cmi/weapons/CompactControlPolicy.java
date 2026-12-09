package local.cmi.weapons;

import local.cmi.missiles.GuidanceMode;

/** Resolves the compact mount's active controller from the current weapon and seeker setting. */
public final class CompactControlPolicy {
    public enum Mode {
        /** Leave aiming/firing to the original controls or Better Targeting's own network. */
        NATIVE_OR_BETTER_TARGETING,
        /** Run only the explicit CMI defensive CIWS coordinator. */
        CIWS,
        /** Run the existing guided-launcher coordinator only for an explicit mode on its seeker. */
        MANAGED_GUIDED_LAUNCHER,
        /** Malformed explicit state must never fall through to another controller. */
        FAIL_CLOSED
    }

    private CompactControlPolicy() {}

    /** For a currently supported gun, an enabled or malformed CIWS value claims its controller slot. */
    public static boolean ciwsOwnsMount(boolean flagPresent, boolean flagWellTyped, boolean enabled) {
        return flagPresent && (!flagWellTyped || enabled);
    }

    /** Better Targeting yields only for the exact live mount whose current CMI mode owns control. */
    public static boolean suppressBetterTargetingTick(boolean exactLiveMount, boolean cmiOwnsMount) {
        return exactLiveMount && cmiOwnsMount;
    }

    public static Mode select(boolean ciwsApplicable, boolean ciwsFlagPresent, boolean ciwsFlagWellTyped,
                              boolean ciwsEnabled, GuidanceMode.Configuration guidanceMode) {
        // A stale CIWS setting is relevant only while a currently installed supported gun can use it.
        if (ciwsApplicable && ciwsFlagPresent) {
            if (!ciwsFlagWellTyped) return Mode.FAIL_CLOSED;
            if (ciwsEnabled) return Mode.CIWS;
        }
        if (guidanceMode == null || guidanceMode == GuidanceMode.Configuration.INVALID) return Mode.FAIL_CLOSED;
        return guidanceMode.isManaged() ? Mode.MANAGED_GUIDED_LAUNCHER : Mode.NATIVE_OR_BETTER_TARGETING;
    }
}
