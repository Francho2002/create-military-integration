package local.cmi.core;
import java.util.UUID;
/** Missing ownership is intentional and never authorizes automatic fire. */
public record Actor(UUID owner, String iff, UUID platform, boolean historicalLaunch) {
    /** Current entity or component identity. */
    public Actor(UUID owner, String iff, UUID platform) {
        this(owner, iff, platform, false);
    }

    /** Identity captured by an accredited launch context; it does not follow later platform ownership. */
    public static Actor historicalLaunch(UUID owner, String iff, UUID platform) {
        return new Actor(owner, iff, platform, true);
    }

    /** A launch platform is historical context, never evidence of current shared membership. */
    public boolean hasCurrentPlatformMembership() {
        return platform != null && !historicalLaunch;
    }
}
