package local.cmi.core;
import java.util.UUID;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
public record MilitaryContact(TargetId id, Vec3 position, Vec3 velocity, AABB bounds,
        UUID owner, UUID platform, boolean projectile, boolean hot, long seenTick) {
    public enum ThermalEvidence { UNKNOWN, ENTITY_FIRE_IMMUNITY_HEURISTIC }

    /** Sable platform contacts have no verified native thermal source in the pinned dependencies. */
    public static MilitaryContact sableSublevel(UUID sublevelId, Vec3 position, Vec3 velocity, AABB bounds,
                                                UUID owner, long seenTick) {
        return new MilitaryContact(new TargetId(TargetId.Kind.SABLE, sublevelId), position, velocity, bounds,
                owner, sublevelId, false, false, seenTick);
    }

    /** The current entity flag is a legacy heuristic, never a temperature measurement. */
    public ThermalEvidence thermalEvidence() {
        return hot ? ThermalEvidence.ENTITY_FIRE_IMMUNITY_HEURISTIC : ThermalEvidence.UNKNOWN;
    }
}
