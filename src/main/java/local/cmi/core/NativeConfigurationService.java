package local.cmi.core;

import java.util.Set;
import java.util.UUID;
import com.mrvew.firecontrol.ship.Ships;
import local.cmi.missiles.GuidanceMode;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/** Server-side ownership and freshness checks shared by native configuration entry points. */
public final class NativeConfigurationService {
    private static final double ACCESS_DISTANCE_SQR = 64.0;
    private static final Set<String> PROFILE_VALUES = Set.of("direct_sable", "explosive_sable");

    public enum Denial {
        NONE, INVALID_REQUEST, WRONG_THREAD, UNAUTHENTICATED, WRONG_DIMENSION, COMPONENT_UNAVAILABLE,
        COMPONENT_REPLACED, WRONG_COMPONENT, OUT_OF_REACH, UNKNOWN_OWNER, OWNER_MISMATCH, STALE_OWNER_DATA,
        INVALID_VALUE
    }

    public record Authorization(Denial denial, MountedBlockReference reference,
                                MountedBlockReference.Resolved resolved, Actor owner, UUID playerId) {
        public boolean allowed() { return denial == Denial.NONE && reference != null && resolved != null && owner != null && playerId != null; }
        public BlockEntity component() { return resolved == null ? null : resolved.blockEntity(); }
    }

    public record SublevelAuthorization(Denial denial, Actor owner, UUID playerId) {
        public boolean allowed() { return denial == Denial.NONE && owner != null && playerId != null; }
    }

    /** Inputs for the exact same fail-closed gate used by live authorization. */
    record AccessFacts(boolean serverThread, boolean authenticated, boolean sameDimension,
                       boolean componentAvailable, boolean sameComponentInstance, boolean expectedType,
                       boolean withinReach, boolean ownerConfirmed, UUID owner, UUID player,
                       boolean ownerDataConsistent) {}
    record PlacementFacts(boolean serverThread, boolean authenticated, boolean placementCommitted,
                          boolean loadedExactComponent, boolean landComponent, boolean supportedType,
                          boolean noOwnerTag, boolean noExistingOwner) {}

    private NativeConfigurationService() {}

    /** Re-resolves the reference, block entity, and owner on the server for every mutation. */
    public static Authorization authorize(ServerLevel context, ServerPlayer player,
                                          MountedBlockReference reference, BlockEntity expectedInstance) {
        if (context == null || player == null || reference == null || expectedInstance == null)
            return denied(Denial.INVALID_REQUEST);
        boolean onServerThread = context.getServer() != null && context.getServer().isSameThread();
        boolean authenticated = player.isAlive() && !player.isSpectator() && player.serverLevel() == context &&
                onServerThread && context.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
        boolean sameDimension = context.dimension().location().equals(reference.dimension());
        MountedBlockReference.Resolved resolved = sameDimension ? reference.resolve(context).orElse(null) : null;
        BlockEntity current = resolved == null ? null : resolved.blockEntity();
        boolean componentAvailable = current != null && !current.isRemoved() && current.getLevel() == resolved.level() &&
                current.getBlockPos().equals(resolved.storedPosition());
        boolean sameInstance = componentAvailable && current == expectedInstance;
        boolean expectedType = componentAvailable && current.getClass() == expectedInstance.getClass();
        Vec3 center = resolved == null ? null : resolved.worldCenter();
        boolean inReach = authenticated && center != null && finite(center) &&
                player.position().distanceToSqr(center) <= ACCESS_DISTANCE_SQR;
        Actor actor = null;
        boolean confirmed = false;
        if (resolved != null) {
            try {
                actor = reference.actor(context);
                confirmed = actor != null && actor.owner() != null && CombatServices.identityConfirmed(resolved.level(), actor);
            } catch (RuntimeException | LinkageError unavailable) {
                actor = null;
                confirmed = false;
            }
        }
        boolean ownerDataConsistent = resolved != null && actor != null && actor.owner() != null &&
                componentOwnerConsistent(reference.space(), resolved.blockEntity(), actor.owner());
        Denial denial = decide(new AccessFacts(onServerThread, authenticated, sameDimension, componentAvailable,
                sameInstance, expectedType, inReach, confirmed, actor == null ? null : actor.owner(),
                player.getUUID(), ownerDataConsistent));
        return denial == Denial.NONE ? new Authorization(Denial.NONE, reference, resolved, actor, player.getUUID()) : denied(denial);
    }

    /** Authorizes a per-ship setting from the currently loaded Sable owner and physical proximity. */
    public static SublevelAuthorization authorizeSublevelOwner(ServerLevel level, ServerPlayer player, UUID subLevelId) {
        if (level == null || player == null || subLevelId == null) return deniedSublevel(Denial.INVALID_REQUEST);
        if (level.getServer() == null || !level.getServer().isSameThread()) return deniedSublevel(Denial.WRONG_THREAD);
        if (!authenticated(level, player)) return deniedSublevel(Denial.UNAUTHENTICATED);
        try {
            SubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container == null) return deniedSublevel(Denial.COMPONENT_UNAVAILABLE);
            SubLevelAccess subLevel = container.getAllSubLevels().stream()
                    .filter(candidate -> !candidate.isRemoved() && subLevelId.equals(candidate.getUniqueId()))
                    .findFirst().orElse(null);
            if (subLevel == null) return deniedSublevel(Denial.COMPONENT_UNAVAILABLE);
            Vec3 center = Ships.boundsCenter(subLevel);
            if (center == null || !finite(center)) return deniedSublevel(Denial.COMPONENT_UNAVAILABLE);
            Actor owner = SableOwnershipAdapter.actor(subLevelId, SableOwnershipAdapter.resolve(level, subLevelId));
            if (!CombatServices.identityConfirmed(level, owner)) return deniedSublevel(Denial.UNKNOWN_OWNER);
            if (!owner.owner().equals(player.getUUID())) return deniedSublevel(Denial.OWNER_MISMATCH);
            if (player.position().distanceToSqr(center) > ACCESS_DISTANCE_SQR)
                return deniedSublevel(Denial.OUT_OF_REACH);
            return new SublevelAuthorization(Denial.NONE, owner, player.getUUID());
        } catch (RuntimeException | LinkageError unavailable) {
            return deniedSublevel(Denial.COMPONENT_UNAVAILABLE);
        }
    }

    /** Transitional owner-only thermal setting; automatic heat detection remains a later integration. */
    public static SublevelAuthorization persistThermalSignature(ServerLevel level, ServerPlayer player,
                                                                UUID subLevelId, boolean enabled) {
        SublevelAuthorization current = authorizeSublevelOwner(level, player, subLevelId);
        if (!current.allowed()) return current;
        SublevelAuthorization fresh = authorizeSublevelOwner(level, player, subLevelId);
        if (!fresh.allowed() || !fresh.playerId().equals(current.playerId()) ||
                !fresh.owner().owner().equals(current.owner().owner())) return deniedSublevel(Denial.STALE_OWNER_DATA);
        CmiData.get(level).hot(subLevelId, enabled);
        return fresh;
    }

    /** Narrow server-persisted switches; arbitrary tags and generic block entities are not accepted. */
    public static boolean persistBoolean(Authorization authorization, String key, boolean value) {
        Authorization current = currentAuthorization(authorization);
        if (current == null) return false;
        BlockEntity component = current.component();
        boolean supported = "cmiManaged".equals(key) && (component instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity ||
                        component instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity);
        if (!supported || component.isRemoved() || component.getLevel() == null ||
                !(component.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return false;
        CompoundTag data = component.getPersistentData();
        if ("cmiManaged".equals(key) && data.contains("cmiRadarAuto") &&
                (!data.contains("cmiRadarAuto", net.minecraft.nbt.Tag.TAG_BYTE) || data.getBoolean("cmiRadarAuto"))) return false;
        if (!writeBooleanValue(data, key, value)) return false;
        component.setChanged();
        sync(component);
        return true;
    }

    /** Persist a typed guidance choice on the exact currently authorized infrared seeker. */
    public static boolean persistGuidanceMode(Authorization authorization, GuidanceMode.Configuration mode) {
        if (mode == null || mode == GuidanceMode.Configuration.INVALID) return false;
        Authorization current = currentAuthorization(authorization);
        if (current == null || !(current.component() instanceof
                riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.infrared_homing.InfraredSeekerGuidanceBlockEntity component) ||
                component.isRemoved() || !(component.getLevel() instanceof ServerLevel level) ||
                level.getServer() == null || !level.getServer().isSameThread()) return false;
        var data = component.getPersistentData();
        if (!GuidanceMode.storeConfiguration(data, mode)) return false;
        component.setChanged();
        sync(component);
        return true;
    }

    /** Saves only the two audited Radar Spear profiles and preserves unrelated persistent fields. */
    public static boolean persistRadarSpearProfile(Authorization authorization, String profile) {
        if (!validRadarSpearProfile(profile)) return false;
        Authorization current = currentAuthorization(authorization);
        if (current == null ||
                (!(current.component() instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity) &&
                        !(current.component() instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity)) ||
                current.component().isRemoved() || !(current.component().getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread())
            return false;
        CompoundTag data = current.component().getPersistentData();
        if (data.contains("cmiRadarAuto") &&
                (!data.contains("cmiRadarAuto", net.minecraft.nbt.Tag.TAG_BYTE) || data.getBoolean("cmiRadarAuto"))) return false;
        if (!writeRadarSpearProfileValue(data, profile, current.owner().owner())) return false;
        current.component().setChanged();
        sync(current.component());
        return true;
    }

    /** Persist a newly placed land component's real player placer, never a later first interactor. */
    public static boolean capturePlacedLandComponent(ServerLevel level, ServerPlayer placer, BlockPos pos,
                                                     net.minecraft.world.level.block.Block expectedBlock,
                                                     BlockEntity expectedInstance, boolean placementCommitted) {
        if (level == null || placer == null || pos == null || expectedBlock == null || expectedInstance == null ||
                level.getServer() == null || !placementCommitted) return false;
        boolean thread = level.getServer().isSameThread();
        if (!thread) return false;
        boolean loaded = level.hasChunkAt(pos);
        boolean exact = loaded && level.getBlockEntity(pos) == expectedInstance && !expectedInstance.isRemoved() &&
                expectedInstance.getLevel() == level && expectedInstance.getBlockPos().equals(pos) &&
                level.getBlockState(pos).is(expectedBlock);
        boolean land = false;
        if (loaded) {
            try { land = CombatServices.sableSubLevelAt(level, pos) == null; }
            catch (RuntimeException | LinkageError unavailable) { land = false; }
        }

        CompoundTag tag = expectedInstance.getPersistentData();
        Actor nativeOrExisting = null;
        if (exact) {
            try { nativeOrExisting = CombatServices.actor(level, pos); }
            catch (RuntimeException | LinkageError unavailable) { return false; }
        }
        PlacementFacts facts = new PlacementFacts(thread, thread && authenticated(level, placer), placementCommitted,
                exact, land, supportsPlacementCapture(expectedInstance), !tag.contains("cmiOwner"),
                nativeOrExisting == null || nativeOrExisting.owner() == null);
        if (!capturePlacementOwner(tag, placer.getUUID(), facts)) return false;
        expectedInstance.setChanged();
        return true;
    }

    /** Only component types whose original APIs have no player-owner field are eligible for placement capture. */
    public static boolean supportsPlacementCapture(BlockEntity component) {
        return component instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity ||
                component instanceof rbasamoyai.createbigcannons.cannon_control.cannon_mount.CannonMountBlockEntity ||
                component instanceof riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.infrared_homing.InfraredSeekerGuidanceBlockEntity ||
                component instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity ||
                component instanceof com.happysg.radar.block.radar.plane.StationaryRadarBlockEntity ||
                component instanceof com.happysg.radar.block.radar.bearing.RadarBearingBlockEntity ||
                component instanceof com.happysg.radar.block.controller.networkcontroller.NetworkFiltererBlockEntity ||
                component instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity;
    }

    /** Fixed profile vocabulary shared by current and future server-side configuration surfaces. */
    public static boolean validRadarSpearProfile(String profile) {
        return profile != null && PROFILE_VALUES.contains(profile);
    }

    static boolean shouldCapturePlacement(PlacementFacts facts) {
        return facts != null && facts.serverThread() && facts.authenticated() && facts.placementCommitted() &&
                facts.loadedExactComponent() && facts.landComponent() && facts.supportedType() && facts.noOwnerTag() &&
                facts.noExistingOwner();
    }

    static boolean capturePlacementOwner(CompoundTag componentData, UUID placer, PlacementFacts facts) {
        if (componentData == null || placer == null || !shouldCapturePlacement(facts)) return false;
        componentData.putUUID("cmiOwner", placer);
        return true;
    }

    static boolean writeBooleanValue(CompoundTag data, String key, boolean value) {
        if (data == null || !("cmiInterceptor".equals(key) || "cmiManaged".equals(key))) return false;
        data.putBoolean(key, value);
        return true;
    }

    static boolean writeRadarSpearProfileValue(CompoundTag data, String profile, UUID owner) {
        if (data == null || !validRadarSpearProfile(profile) || owner == null) return false;
        data.putBoolean("cmiManaged", true);
        data.putUUID("cmiOwner", owner);
        data.putString("cmiRadarProfile", profile);
        return true;
    }

    static Denial decide(AccessFacts facts) {
        if (facts == null) return Denial.INVALID_REQUEST;
        if (!facts.serverThread()) return Denial.WRONG_THREAD;
        if (!facts.authenticated()) return Denial.UNAUTHENTICATED;
        if (!facts.sameDimension()) return Denial.WRONG_DIMENSION;
        if (!facts.componentAvailable()) return Denial.COMPONENT_UNAVAILABLE;
        if (!facts.sameComponentInstance()) return Denial.COMPONENT_REPLACED;
        if (!facts.expectedType()) return Denial.WRONG_COMPONENT;
        if (!facts.withinReach()) return Denial.OUT_OF_REACH;
        if (!facts.ownerConfirmed() || facts.owner() == null) return Denial.UNKNOWN_OWNER;
        if (facts.player() == null || !facts.owner().equals(facts.player())) return Denial.OWNER_MISMATCH;
        if (!facts.ownerDataConsistent()) return Denial.STALE_OWNER_DATA;
        return Denial.NONE;
    }

    static boolean componentOwnerConsistent(MountedBlockReference.Space space, BlockEntity currentComponent,
                                            UUID effectiveOwner) {
        if (space == MountedBlockReference.Space.SABLE) return effectiveOwner != null;
        if (space != MountedBlockReference.Space.WORLD || effectiveOwner == null) return false;
        LandComponentOwnership.Resolution ownership = LandComponentOwnership.resolve(currentComponent);
        return ownership.confirmed() && effectiveOwner.equals(ownership.actor().owner());
    }

    static boolean componentOwnerConsistent(MountedBlockReference.Space space, boolean currentComponent,
                                            boolean nativeOwnerSource, UUID nativeOwner, String nativeIff,
                                            CompoundTag componentData, UUID effectiveOwner) {
        if (space == MountedBlockReference.Space.SABLE) return effectiveOwner != null;
        if (space != MountedBlockReference.Space.WORLD || effectiveOwner == null) return false;
        LandComponentOwnership.Resolution ownership = LandComponentOwnership.resolveWorld(currentComponent,
                nativeOwnerSource, nativeOwner, nativeIff, componentData);
        return ownership.confirmed() && effectiveOwner.equals(ownership.actor().owner());
    }

    private static Authorization currentAuthorization(Authorization previous) {
        if (previous == null || !previous.allowed() || previous.resolved().level().getServer() == null) return null;
        try {
            ServerLevel level = previous.resolved().level();
            if (!level.getServer().isSameThread()) return null;
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(previous.playerId());
            if (player == null) return null;
            Authorization current = authorize(level, player, previous.reference(), previous.component());
            return currentAuthorizationMatches(current != null && current.allowed(), previous.playerId(),
                    previous.owner().owner(), current == null ? null : current.playerId(),
                    current == null || current.owner() == null ? null : current.owner().owner(),
                    current != null && current.component() == previous.component()) ? current : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    /** Rechecks an endpoint selected while the player was in reach, without requiring both endpoints to remain close together. */
    static boolean selectedEndpointStillValid(Authorization previous, ServerPlayer player) {
        if (previous == null || !previous.allowed() || player == null || previous.resolved().level().getServer() == null)
            return false;
        try {
            ServerLevel level = previous.resolved().level();
            if (!level.getServer().isSameThread() || player.serverLevel() != level ||
                    level.getServer().getPlayerList().getPlayer(player.getUUID()) != player ||
                    !player.isAlive() || player.isSpectator() || !player.getUUID().equals(previous.playerId())) return false;
            var resolved = previous.reference().resolve(level).orElse(null);
            if (resolved == null || resolved.blockEntity() != previous.component() ||
                    resolved.blockEntity().isRemoved() || resolved.blockEntity().getLevel() != level) return false;
            Actor owner = previous.reference().actor(level);
            return owner != null && owner.owner() != null && owner.owner().equals(previous.owner().owner()) &&
                    owner.owner().equals(player.getUUID()) && CombatServices.identityConfirmed(level, owner) &&
                    componentOwnerConsistent(previous.reference().space(), resolved.blockEntity(), owner.owner());
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static void sync(BlockEntity component) {
        if (component == null || component.getLevel() == null) return;
        if (component instanceof com.simibubi.create.foundation.blockEntity.SyncedBlockEntity synced) {
            synced.sendData();
            return;
        }
        var level = component.getLevel();
        if (!level.isClientSide()) level.sendBlockUpdated(component.getBlockPos(), component.getBlockState(),
                component.getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    static boolean currentAuthorizationMatches(boolean currentAllowed, UUID previousPlayer, UUID previousOwner,
                                               UUID currentPlayer, UUID currentOwner, boolean sameComponentInstance) {
        return currentAllowed && sameComponentInstance && previousPlayer != null && previousPlayer.equals(currentPlayer) &&
                previousOwner != null && previousOwner.equals(currentOwner);
    }

    private static boolean authenticated(ServerLevel level, ServerPlayer player) {
        return level.getServer() != null && level.getServer().isSameThread() && player.isAlive() && !player.isSpectator() && player.serverLevel() == level &&
                level.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
    }

    private static boolean finite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static Authorization denied(Denial denial) { return new Authorization(denial, null, null, null, null); }
    private static SublevelAuthorization deniedSublevel(Denial denial) { return new SublevelAuthorization(denial, null, null); }
}
