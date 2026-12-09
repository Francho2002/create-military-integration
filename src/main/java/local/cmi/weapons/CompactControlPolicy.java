package local.cmi.weapons;

/** Resolves the compact mount's one active controller from its persisted CIWS override. */
public final class CompactControlPolicy {
    public enum Mode {
        /** Leave aiming/firing to the original controls or Better Targeting's own network. */
        NATIVE_OR_BETTER_TARGETING,
        /** Run only the explicit CMI defensive CIWS coordinator. */
        CIWS,
        /** Preserve the existing, separately assigned guided-launcher path. */
        MANAGED_GUIDED_LAUNCHER,
        /** Malformed explicit state must never fall through to another controller. */
        FAIL_CLOSED
    }

    private CompactControlPolicy() {}

    public static Mode select(boolean ciwsFlagPresent, boolean ciwsFlagWellTyped,
                              boolean ciwsEnabled, boolean guidedLauncher) {
        if (ciwsFlagPresent) {
            if (!ciwsFlagWellTyped) return Mode.FAIL_CLOSED;
            return ciwsEnabled ? Mode.CIWS : Mode.NATIVE_OR_BETTER_TARGETING;
        }
        return guidedLauncher ? Mode.MANAGED_GUIDED_LAUNCHER : Mode.NATIVE_OR_BETTER_TARGETING;
    }
}
