package local.cmi.core;

import com.swigbox.sablecleanup.api.SableCleanupApi;
import com.swigbox.sablecleanup.api.SubLevelOwner;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;

/** Resolves vehicle ownership from Sable Cleanup without persisting a competing CMI owner registry. */
public final class SableOwnershipAdapter {
    public enum Confidence { CONFIRMED, PROVISIONAL, UNKNOWN }

    public record Resolution(UUID playerId, String name, SubLevelOwner.Source source, Confidence confidence) {
        public Resolution {
            name = name == null ? "" : name;
            confidence = confidence == null ? Confidence.UNKNOWN : confidence;
        }

        public boolean confirmed() { return confidence == Confidence.CONFIRMED && playerId != null; }
    }

    private static final Resolution UNKNOWN = new Resolution(null, "", null, Confidence.UNKNOWN);

    private SableOwnershipAdapter() {}

    /** The API is queried on each authority resolution; no owner cache outlives Cleanup's records. */
    public static Resolution resolve(ServerLevel level, UUID subLevelId) {
        if (level == null || subLevelId == null) return UNKNOWN;
        if (!level.getServer().isSameThread()) throw new IllegalStateException("Sable ownership queried off server thread");
        return classify(SableCleanupApi.getOwner(level, subLevelId));
    }

    /** Pure classification shared by deterministic regression tests. */
    public static Resolution classify(Optional<SubLevelOwner> result) {
        if (result == null || result.isEmpty()) return UNKNOWN;
        SubLevelOwner owner = result.get();
        UUID playerId = owner.playerId();
        SubLevelOwner.Source source = owner.source();
        if (playerId == null || source == null) return UNKNOWN;
        Confidence confidence;
        if (source == SubLevelOwner.Source.ASSEMBLED || source == SubLevelOwner.Source.REPORTED) confidence = Confidence.CONFIRMED;
        else if (source == SubLevelOwner.Source.INHERITED || source == SubLevelOwner.Source.MACHINE_PLACER ||
                source == SubLevelOwner.Source.GUESSED) confidence = Confidence.PROVISIONAL;
        else return UNKNOWN;
        return new Resolution(playerId, owner.name(), source, confidence);
    }

    /** Provisional and unknown records never become an authorized Actor identity. */
    public static Actor actor(UUID subLevelId, Resolution resolution) {
        UUID authorizedOwner = resolution != null && resolution.confirmed() ? resolution.playerId() : null;
        return new Actor(authorizedOwner, "", subLevelId);
    }

    /** Adds a block's native IFF only when that block independently identifies the confirmed vehicle owner. */
    public static Actor actorWithNativeIff(UUID subLevelId, Resolution resolution, UUID componentOwner, String nativeIff) {
        Actor vehicle = actor(subLevelId, resolution);
        if (vehicle.owner() == null) return vehicle;
        if (componentOwner == null || !vehicle.owner().equals(componentOwner)) return new Actor(null, "", subLevelId);
        return new Actor(vehicle.owner(), nativeIff == null ? "" : nativeIff, subLevelId);
    }

    public static boolean mayClaimBlock(boolean belongsToSableSubLevel) {
        return !belongsToSableSubLevel;
    }
}
