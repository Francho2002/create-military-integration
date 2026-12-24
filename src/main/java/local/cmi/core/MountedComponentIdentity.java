package local.cmi.core;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Versioned component-local identity. It supplements location and never grants authority by itself. */
public final class MountedComponentIdentity {
    public static final String VERSION_KEY = "cmiMountedIdentityVersion";
    public static final String ID_KEY = "cmiMountedIdentityId";
    public static final String DIMENSION_KEY = "cmiMountedIdentityDimension";
    public static final String FAMILY_KEY = "cmiMountedIdentityFamily";
    public static final String REVOKED_KEY = "cmiMountedIdentityRevoked";
    public static final int VERSION = 1;

    public record Identity(UUID id, ResourceLocation dimension, ResourceLocation family) {
        public Identity {
            if (id == null || new UUID(0L, 0L).equals(id) || dimension == null || family == null)
                throw new IllegalArgumentException("invalid mounted component identity");
        }
    }

    public record PlacementFacts(boolean serverThread, boolean authenticated, boolean committed,
                                 boolean exactCurrentInstance, boolean supportedComponent,
                                 boolean validDimension) {}

    private MountedComponentIdentity() {}

    /** Reads only a complete v1 identity matching the current component's actual dimension and family. */
    public static Optional<Identity> read(CompoundTag data, ResourceLocation currentDimension,
                                          ResourceLocation currentFamily) {
        if (data == null || revoked(data) || currentDimension == null || currentFamily == null) return Optional.empty();
        boolean any = data.contains(VERSION_KEY) || data.contains(ID_KEY) || data.contains(DIMENSION_KEY) ||
                data.contains(FAMILY_KEY);
        if (!any || !data.contains(VERSION_KEY, Tag.TAG_INT) || data.getInt(VERSION_KEY) != VERSION ||
                !data.hasUUID(ID_KEY) || !data.contains(DIMENSION_KEY, Tag.TAG_STRING) ||
                !data.contains(FAMILY_KEY, Tag.TAG_STRING)) return Optional.empty();
        try {
            ResourceLocation dimension = ResourceLocation.parse(data.getString(DIMENSION_KEY));
            ResourceLocation family = ResourceLocation.parse(data.getString(FAMILY_KEY));
            UUID id = data.getUUID(ID_KEY);
            if (!dimension.equals(currentDimension) || !family.equals(currentFamily) ||
                    new UUID(0L, 0L).equals(id)) return Optional.empty();
            return Optional.of(new Identity(id, dimension, family));
        } catch (RuntimeException malformed) {
            return Optional.empty();
        }
    }

    public static Optional<Identity> read(BlockEntity component) {
        if (component == null || component.getLevel() == null || !supports(component)) return Optional.empty();
        ResourceLocation family = family(component);
        if (family == null) return Optional.empty();
        return read(component.getPersistentData(), component.getLevel().dimension().location(), family);
    }

    /** Creates a fresh identity only after the original placement event has definitively committed. */
    public static boolean captureCommittedPlacement(BlockEntity component, LevelAccessor eventLevel,
                                                    ServerPlayer placer, BlockPos position,
                                                    Block expectedBlock, boolean committed) {
        ServerLevel serverLevel = placer == null ? null : placer.serverLevel();
        if (!supports(component) || eventLevel != serverLevel || serverLevel == null || position == null || expectedBlock == null ||
                eventLevel.isClientSide() || serverLevel.getServer() == null || !serverLevel.getServer().isSameThread()) return false;
        boolean authenticated = placer.isAlive() && !placer.isSpectator() &&
                component.getLevel() != null && placer.serverLevel().dimension().location().equals(component.getLevel().dimension().location()) &&
                serverLevel.getServer().getPlayerList().getPlayer(placer.getUUID()) == placer;
        boolean exact = committed && eventLevel.hasChunkAt(position) && eventLevel.getBlockEntity(position) == component &&
                !component.isRemoved() && component.getLevel() != null &&
                eventLevel.getBlockState(position).getBlock() == expectedBlock;
        if (!exact || !authenticated) return false;
        // Copied land NBT must not turn a foreign or malformed owner into a fresh identity.
        // Sable ownership is resolved separately by Cleanup.
        if (component.getLevel() != serverLevel) return false;
        try {
            if (CombatServices.sableSubLevelAt(serverLevel, position) == null) {
                if (!MountedBlockReference.isPhysicalWorldPosition(serverLevel, position)) return false;
                var ownership = LandComponentOwnership.resolveForPlacement(component);
                if (ownership.conflict() || ownership.confirmed() &&
                        !placer.getUUID().equals(ownership.actor().owner())) return false;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
        ResourceLocation family = family(component);
        ResourceLocation dimension = component.getLevel() == null ? null : component.getLevel().dimension().location();
        PlacementFacts facts = new PlacementFacts(serverLevel.getServer().isSameThread(), authenticated, committed,
                exact, supports(component), family != null && dimension != null);
        if (family == null || !capture(component.getPersistentData(), UUID.randomUUID(), dimension, family, facts)) return false;
        component.setChanged();
        return true;
    }

    /** Revokes copied identity as soon as a replacement placement is observed; the next-tick check may mint a fresh id. */
    public static boolean invalidateForPlacementAttempt(BlockEntity component, ServerLevel serverLevel) {
        if (!supports(component) || serverLevel == null || serverLevel.getServer() == null ||
                !serverLevel.getServer().isSameThread()) return false;
        invalidate(component.getPersistentData());
        component.setChanged();
        return true;
    }

    /** Pure invalidator so regressions can verify that an observed replacement cannot reuse copied identity. */
    public static boolean invalidate(CompoundTag data) {
        if (data == null) return false;
        boolean hadIdentity = data.contains(VERSION_KEY) || data.contains(ID_KEY) || data.contains(DIMENSION_KEY) ||
                data.contains(FAMILY_KEY);
        data.remove(VERSION_KEY);
        data.remove(ID_KEY);
        data.remove(DIMENSION_KEY);
        data.remove(FAMILY_KEY);
        data.putBoolean(REVOKED_KEY, true);
        return hadIdentity;
    }

    /** Pure writer used by the production placement path and deterministic regressions. */
    public static boolean capture(CompoundTag data, UUID freshId, ResourceLocation dimension,
                                  ResourceLocation family, PlacementFacts facts) {
        if (data == null || freshId == null || new UUID(0L, 0L).equals(freshId) || dimension == null || family == null ||
                facts == null || !facts.serverThread() || !facts.authenticated() || !facts.committed() ||
                !facts.exactCurrentInstance() || !facts.supportedComponent() || !facts.validDimension()) return false;
        data.remove(VERSION_KEY);
        data.remove(ID_KEY);
        data.remove(DIMENSION_KEY);
        data.remove(FAMILY_KEY);
        data.remove(REVOKED_KEY);
        data.putInt(VERSION_KEY, VERSION);
        data.putUUID(ID_KEY, freshId);
        data.putString(DIMENSION_KEY, dimension.toString());
        data.putString(FAMILY_KEY, family.toString());
        return true;
    }

    /** An observed replacement cannot use copied owner data while its identity is revoked. */
    public static boolean revoked(CompoundTag data) {
        return data != null && data.contains(REVOKED_KEY);
    }

    public static boolean matches(BlockEntity component, Identity expected) {
        if (expected == null) return false;
        return read(component).map(expected::equals).orElse(false);
    }

    /** The two audited Warium Radar Spear states retain identity only through its full-NBT reload transfer. */
    public static ResourceLocation familyForType(Class<?> componentType, ResourceLocation registeredFamily) {
        if (componentType == null || registeredFamily == null) return null;
        if (com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity.class.isAssignableFrom(componentType) ||
                com.wariumce.block.entity.EmptyMissileHardpointBlockEntity.class.isAssignableFrom(componentType))
            return ResourceLocation.parse("cmi:warium_radar_spear_hardpoint");
        return registeredFamily;
    }

    public static boolean supports(BlockEntity component) {
        return component != null && NativeComponentOwnershipPolicy.supportsPlacementCapture(component);
    }

    /** Loaded and empty Radar Spear variants share identity only across Warium's audited NBT reload transfer. */
    public static ResourceLocation family(BlockEntity component) {
        if (component == null || !supports(component)) return null;
        return familyForType(component.getClass(), BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(component.getType()));
    }
}
