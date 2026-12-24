package local.cmi.core;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Resolves ownership from the live land component, never from a coordinate-only SavedData entry. */
public final class LandComponentOwnership {
    public record Resolution(Actor actor, boolean confirmed, boolean conflict) {
        static Resolution unknown() { return new Resolution(new Actor(null, "", null), false, false); }
        static Resolution conflictResult() { return new Resolution(new Actor(null, "", null), false, true); }
    }

    private LandComponentOwnership() {}

    public static Resolution resolve(BlockEntity component) {
        if (component != null && MountedComponentIdentity.revoked(component.getPersistentData())) return Resolution.unknown();
        return resolveForPlacement(component);
    }

    /** Reads existing evidence only to reject conflicting placement data; never authorizes an action. */
    static Resolution resolveForPlacement(BlockEntity component) {
        if (component == null || component.isRemoved() || component.getLevel() == null) return Resolution.unknown();
        if (component instanceof com.mrvew.firecontrol.block.BallisticComputerBlockEntity computer)
            return resolveWorldEvidence(true, true, computer.owner(), computer.iffCode(), component.getPersistentData());
        return resolveWorldEvidence(true, false, null, "", component.getPersistentData());
    }

    /** Core resolver is shared by combat identity and configuration authorization. */
    static Resolution resolveWorld(boolean currentComponent, boolean nativeOwnerSource, UUID nativeOwner,
                                  String nativeIff, CompoundTag componentData) {
        if (MountedComponentIdentity.revoked(componentData)) return Resolution.unknown();
        return resolveWorldEvidence(currentComponent, nativeOwnerSource, nativeOwner, nativeIff, componentData);
    }

    private static Resolution resolveWorldEvidence(boolean currentComponent, boolean nativeOwnerSource, UUID nativeOwner,
                                  String nativeIff, CompoundTag componentData) {
        if (!currentComponent || componentData == null) return Resolution.unknown();
        boolean hasCmiOwner = componentData.contains("cmiOwner");
        if (hasCmiOwner && (!componentData.hasUUID("cmiOwner") ||
                new UUID(0L, 0L).equals(componentData.getUUID("cmiOwner")))) return Resolution.conflictResult();

        if (nativeOwnerSource) {
            if (nativeOwner == null || new UUID(0L, 0L).equals(nativeOwner))
                return hasCmiOwner ? Resolution.conflictResult() : Resolution.unknown();
            if (hasCmiOwner && !nativeOwner.equals(componentData.getUUID("cmiOwner"))) return Resolution.conflictResult();
            return new Resolution(new Actor(nativeOwner, nativeIff == null ? "" : nativeIff, null), true, false);
        }

        if (!hasCmiOwner) return Resolution.unknown();
        String iff = componentData.contains("cmiIff", net.minecraft.nbt.Tag.TAG_STRING)
                ? componentData.getString("cmiIff") : "";
        return new Resolution(new Actor(componentData.getUUID("cmiOwner"), iff, null), true, false);
    }

    public static boolean hasNativeOwnerSource(BlockEntity component) {
        return component instanceof com.mrvew.firecontrol.block.BallisticComputerBlockEntity;
    }
}
