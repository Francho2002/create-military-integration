package local.cmi.core;

import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import java.util.UUID;

/** Test-only bridge to package-private production attribution; no mock behavior is introduced. */
public final class DiplomacyProductionTestAccess {
    private DiplomacyProductionTestAccess() {}
    public static Actor projectileActor(CompoundTag tag, Supplier<Actor> nativeOwner) {
        return CombatServices.projectileActor(tag, nativeOwner);
    }
    public static Relation resolveKnownOwnerRelation(UUID observer, UUID target, boolean nativeIffFriend, Relation diplomacy) {
        return CombatServices.resolveKnownOwnerRelation(observer, target, nativeIffFriend, diplomacy);
    }
}
