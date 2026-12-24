package local.cmi.diplomacy;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.savedata.IServerColonySaveData;
import dev.ftb.mods.ftbchunks.FTBChunksExpected;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import local.cmi.core.Relation;
import local.cmi.core.MountedBlockReference;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.InteractionHand;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.EntityEvent;

/** Read-only access to the native colony index. Colony ownership is never inferred from a position. */
public final class MineColoniesTerritory {
    public enum Status { NOT_INSTALLED, UNCLAIMED, CLAIMED, UNKNOWN }

    public record Colony(ResourceKey<Level> dimension, int id, String name, UUID owner,
                         UUID ownerTeam, BlockPos center) {
        public Colony {
            if (dimension == null || id <= 0 || name == null || name.isBlank() ||
                    !validOwner(owner) || center == null) throw new IllegalArgumentException("Invalid colony");
            center = center.immutable();
        }
    }

    public record Inspection(Status status, Colony colony) {
        public Inspection {
            if (status == null || status != Status.CLAIMED) colony = null;
        }
    }

    private MineColoniesTerritory() {}

    public static boolean blocks(Status status) {
        return status != Status.NOT_INSTALLED && status != Status.UNCLAIMED;
    }

    /** Retained for callers that only need the conservative protection result. */
    static Status classify(boolean physicalAndLoaded, boolean installed, BooleanSupplier nativeClaim) {
        if (!physicalAndLoaded) return Status.UNKNOWN;
        if (!installed) return Status.NOT_INSTALLED;
        if (nativeClaim == null) return Status.UNKNOWN;
        try { return nativeClaim.getAsBoolean() ? Status.CLAIMED : Status.UNCLAIMED; }
        catch (RuntimeException | LinkageError unavailable) { return Status.UNKNOWN; }
    }

    /** The native index lookup does not load chunks. Unknown or overlapping native claims stay protected. */
    public static Status resolve(ServerLevel level, BlockPos position) {
        if (!MountedBlockReference.isPhysicalWorldPosition(level, position)) return Status.UNKNOWN;
        return indexedStatus(level, position);
    }

    /** Native claim lookup only. Does not request a world chunk. Nonphysical plot positions
     * are left to their native handlers and must never be interpreted as colony territory. */
    enum PlacementScope { OUTSIDE, CLAIMED, UNKNOWN }

    static PlacementScope placementScope(ServerLevel level, BlockPos position) {
        if (level == null || position == null || level.getServer() == null || !level.getServer().isSameThread() ||
                position.getY() < level.getMinBuildHeight() || position.getY() >= level.getMaxBuildHeight() ||
                !level.getWorldBorder().isWithinBounds(position)) return PlacementScope.UNKNOWN;
        Status status = indexedStatus(level, position);
        if (status == Status.NOT_INSTALLED || status == Status.UNCLAIMED) return PlacementScope.OUTSIDE;
        try {
            var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
            if (container == null) return PlacementScope.UNKNOWN;
            if (container.getPlot(new ChunkPos(position)) != null) return PlacementScope.OUTSIDE;
        } catch (RuntimeException | LinkageError unavailable) { return PlacementScope.UNKNOWN; }
        return switch (status) {
            case NOT_INSTALLED, UNCLAIMED -> PlacementScope.OUTSIDE;
            case CLAIMED -> PlacementScope.CLAIMED;
            case UNKNOWN -> PlacementScope.UNKNOWN;
        };
    }

    private static Status indexedStatus(ServerLevel level, BlockPos position) {
        try {
            if (!ModList.get().isLoaded("minecolonies")) return Status.NOT_INSTALLED;
            IColonyManager manager = IColonyManager.getInstance();
            if (manager == null) return Status.UNKNOWN;
            Status status = claimStatus(manager.getClaimData(level.dimension(), new ChunkPos(position)));
            // A dimension with no colonies need not have native saved data yet. The native
            // claim index is authoritative for absence; a claim without its saved data is not.
            if (status == Status.CLAIMED && IServerColonySaveData.getSaveData(level) == null) return Status.UNKNOWN;
            return status;
        } catch (RuntimeException | LinkageError unavailable) { return Status.UNKNOWN; }
    }

    /** Used only to avoid treating an unresolved native claim as open territory. */
    static boolean hasIndexedClaim(ServerLevel level, BlockPos position) {
        if (level == null || position == null) return false;
        try {
            var manager = IColonyManager.getInstance();
            var claim = manager == null ? null : manager.getClaimData(level.dimension(), new ChunkPos(position));
            return claim != null && claimStatus(claim) != Status.UNCLAIMED;
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    /** Resolve native identity and the owner's current FTB team for this operation only. */
    public static Inspection inspect(ServerLevel level, BlockPos position) {
        Status status = resolve(level, position);
        if (status != Status.CLAIMED) return new Inspection(status, null);
        try {
            IColonyManager manager = IColonyManager.getInstance();
            IChunkClaimData claim = manager.getClaimData(level.dimension(), new ChunkPos(position));
            if (claimStatus(claim) != Status.CLAIMED) return new Inspection(Status.UNKNOWN, null);
            IColony colony = manager.getColonyByDimension(claim.getOwningColony(), level.dimension());
            Colony identity = identity(colony, level.dimension());
            return identity == null ? new Inspection(Status.UNKNOWN, null) : new Inspection(Status.CLAIMED, identity);
        } catch (RuntimeException | LinkageError unavailable) { return new Inspection(Status.UNKNOWN, null); }
    }

    public static Status claimStatus(IChunkClaimData claim) {
        if (claim == null) return Status.UNCLAIMED;
        try {
            int owner = claim.getOwningColony();
            List<Integer> claims = claim.getStaticClaimColonies();
            var buildings = claim.getAllClaimingBuildings();
            if (claims == null || buildings == null) return Status.UNKNOWN;
            var claimants = new HashSet<>(claims);
            claimants.addAll(buildings.keySet());
            if (owner == 0 && claimants.isEmpty()) return Status.UNCLAIMED;
            if (owner <= 0 || !claimants.contains(owner) ||
                    claimants.stream().anyMatch(id -> id == null || id <= 0 || id != owner))
                return Status.UNKNOWN;
            return Status.CLAIMED;
        } catch (RuntimeException | LinkageError unavailable) { return Status.UNKNOWN; }
    }

    static boolean validOwner(UUID owner) {
        return owner != null && (owner.getMostSignificantBits() != 0 || owner.getLeastSignificantBits() != 0);
    }

    /** A native owner entry and owner UUID must agree; FTB membership is resolved on every read. */
    public static Colony identity(IColony colony, ResourceKey<Level> dimension) {
        return identity(colony, dimension, FtbDiplomacyAdapter::effectiveTeamId);
    }

    static Colony identity(IColony colony, ResourceKey<Level> dimension, Function<UUID, UUID> teamResolver) {
        if (colony == null || dimension == null || colony.isRemote() || colony.getID() <= 0 ||
                !dimension.equals(colony.getDimension())) return null;
        IPermissions permissions = colony.getPermissions();
        if (permissions == null) return null;
        var entry = permissions.getOwnerEntry();
        if (entry == null || entry.getValue() == null || entry.getValue().getRank() == null ||
                permissions.getRankOwner() == null ||
                entry.getValue().getRank().getId() != permissions.getRankOwner().getId()) return null;
        var owners = permissions.getPlayersByRank(permissions.getRankOwner());
        if (owners == null || owners.size() != 1 || !owners.contains(entry.getValue())) return null;
        UUID owner = entry.getKey();
        if (!validOwner(owner) || !owner.equals(entry.getValue().getID()) || !owner.equals(permissions.getOwner())) return null;
        String name = safeName(colony.getName());
        BlockPos center = colony.getCenter();
        if (name == null || center == null || Math.abs((long)center.getX()) >= 30_000_000L ||
                Math.abs((long)center.getZ()) >= 30_000_000L) return null;
        UUID team = teamResolver.apply(owner);
        return new Colony(dimension, colony.getID(), name, owner, validOwner(team) ? team : null, center);
    }

    static String safeName(String name) {
        if (name == null) return null;
        String clean = name.replaceAll("[\\p{Cntrl}§]", "").strip();
        if (clean.isEmpty()) return null;
        if (clean.length() <= 64) return clean;
        return clean.substring(0, Character.isHighSurrogate(clean.charAt(63)) ? 63 : 64);
    }

    /** Native rank permissions remain mandatory, and cannot override an independent FTB claim. */
    public static boolean allowsNativeEdit(ServerLevel level, BlockPos position, ServerPlayer player, Action action) {
        return allowsNativeEdit(level, position, player, action, InteractionHand.MAIN_HAND);
    }

    static boolean allowsNativeEdit(ServerLevel level, BlockPos position, ServerPlayer player, Action action,
                                    InteractionHand hand) {
        return allowsNativeEdit(level, position, player, action, hand, false);
    }

    /** A native free-interaction or toggleable exception still needs independent CMI approval. */
    static boolean allowsNativeInteractionException(ServerLevel level, BlockPos position, ServerPlayer player,
                                                     Action action, InteractionHand hand) {
        return allowsNativeEdit(level, position, player, action, hand, true);
    }

    private static boolean allowsNativeEdit(ServerLevel level, BlockPos position, ServerPlayer player, Action action,
                                             InteractionHand hand, boolean nativeException) {
        Inspection inspection = inspect(level, position);
        if (inspection.status() == Status.NOT_INSTALLED || inspection.status() == Status.UNCLAIMED) return true;
        if (inspection.status() != Status.CLAIMED || inspection.colony() == null || player == null || action == null || hand == null ||
                level.getServer() == null || !level.getServer().isSameThread() || player.serverLevel() != level ||
                !player.isAlive() || player.isSpectator() ||
                level.getServer().getPlayerList().getPlayer(player.getUUID()) != player) return false;
        try {
            Colony identity = inspection.colony();
            if (identity.ownerTeam() == null) return false;
            var ftb = FtbTerritoryAdapter.resolve(level, position, player.getUUID());
            boolean overlap = compatibleOverlap(ftb.status(), ftb.teamId(), identity.ownerTeam());
            if (!overlap) return false;
            var pair = FtbDiplomacyAdapter.assessPair(player.getUUID(), identity.owner());
            var state = classifyOperational(identity, pair,
                    FtbDiplomacyAdapter.territorialPolicy(identity.ownerTeam()));
            // A territorial policy governs presence. It never supplies a block-edit permission.
            if (!administrativeDiplomacyAllows(state, pair)) return false;
            boolean ftbAllows = ftb.status() != FtbTerritoryAdapter.Status.CLAIMED ||
                    nativeFtbAllows(position, player, action, hand);
            if (!ftbAllows) return false;
            IColony current = IColonyManager.getInstance().getColonyByDimension(identity.id(), level.dimension());
            Colony rechecked = identity(current, level.dimension());
            boolean same = sameIdentity(identity, rechecked);
            return permitsEdit(state, pair, overlap, ftbAllows, same,
                    same && (nativeException || current.getPermissions().hasPermission(player, action)));
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    private static boolean nativeFtbAllows(BlockPos position, ServerPlayer player, Action action, InteractionHand hand) {
        var api = FTBChunksAPI.api();
        if (api == null || !api.isManagerLoaded() || api.getManager() == null) return false;
        var protection = switch (action) {
            case BREAK_BLOCKS, BREAK_HUTS -> FTBChunksExpected.getBlockBreakProtection();
            case PLACE_BLOCKS, PLACE_HUTS -> FTBChunksExpected.getBlockPlaceProtection();
            default -> FTBChunksExpected.getBlockInteractProtection();
        };
        return !api.getManager().shouldPreventInteraction(player, hand, position, protection, null);
    }

    static boolean administrativeDiplomacyAllows(OperationalState state, FtbDiplomacyAdapter.PairAssessment pair) {
        return pair != null && pair.available() && !pair.contradictory() &&
                !pair.observerDirectedHostility() && !pair.targetDirectedHostility() && !pair.reciprocalWar() &&
                pair.observerRelation() != Relation.ENEMY && pair.targetRelation() != Relation.ENEMY &&
                (state == OperationalState.FRIENDLY || state == OperationalState.NEUTRAL);
    }

    /** Every independent authority must agree at the time of the edit. */
    static boolean permitsEdit(OperationalState state, FtbDiplomacyAdapter.PairAssessment pair,
            boolean compatibleClaims, boolean ftbAllows, boolean sameColony, boolean nativePermission) {
        return compatibleClaims && ftbAllows && sameColony && nativePermission &&
                administrativeDiplomacyAllows(state, pair);
    }

    /** Classifies presence with the same territorial policy used by FTB claims. */
    static OperationalState classifyOperational(Colony colony, FtbDiplomacyAdapter.PairAssessment pair,
                                                FtbDiplomacyProperties.TerritorialPolicy policy) {
        if (colony == null || colony.ownerTeam() == null || pair == null || !pair.available() ||
                pair.contradictory() || pair.targetTeamId() == null && !pair.sameEffectiveTeam() ||
                pair.targetTeamId() != null && !colony.ownerTeam().equals(pair.targetTeamId()))
            return OperationalState.UNKNOWN;
        if (pair.sameEffectiveTeam() || pair.observerRelation() == Relation.FRIEND ||
                colony.ownerTeam().equals(pair.observerTeamId()))
            return OperationalState.FRIENDLY;
        if (pair.observerRelation() == Relation.UNKNOWN || pair.targetRelation() == Relation.UNKNOWN)
            return OperationalState.UNKNOWN;
        if (pair.reciprocalWar()) return OperationalState.ENEMY;
        if (pair.observerDirectedHostility()) {
            return policy == FtbDiplomacyProperties.TerritorialPolicy.OPEN
                    ? OperationalState.NEUTRAL : OperationalState.HOSTILE_INTRUDER;
        }
        return OperationalState.NEUTRAL;
    }

    /** Evaluate entry against the owner's current team, without creating or changing any claim. */
    public static void onEnteringSection(EntityEvent.EnteringSection event) {
        if (!event.didChunkChange() || !(event.getEntity() instanceof ServerPlayer player) ||
                !(player.level() instanceof ServerLevel level) || level.getServer() == null ||
                !level.getServer().isSameThread() ||
                level.getServer().getPlayerList().getPlayer(player.getUUID()) != player) return;
        var section = event.getNewPos();
        var position = new BlockPos(section.minBlockX(), player.getBlockY(), section.minBlockZ());
        var inspection = inspect(level, position);
        Colony colony = inspection.colony();
        if (colony == null || colony.ownerTeam() == null) return;
        var ftb = FtbTerritoryAdapter.resolve(level, position, player.getUUID());
        if (!compatibleOverlap(ftb.status(), ftb.teamId(), colony.ownerTeam())) return;
        var pair = FtbDiplomacyAdapter.assessPair(player.getUUID(), colony.owner());
        var policy = FtbDiplomacyAdapter.territorialPolicy(colony.ownerTeam());
        var state = classifyOperational(colony, pair, policy);
        if (pair != null)
            FtbTerritoryAdapter.notifyColonyIncursion(level, colony.ownerTeam(), pair.observerTeamId(), state, policy);
    }

    /** A native administrative permission provides independent evidence for explicit re-accreditation. */
    public static boolean allowsAdministration(ServerLevel level, BlockPos position, ServerPlayer player) {
        if (!allowsNativeEdit(level, position, player, Action.MANAGE_HUTS)) return false;
        Inspection inspection = inspect(level, position);
        return inspection.status() == Status.CLAIMED && inspection.colony() != null;
    }

    /** Map centers can be unloaded. This checks coordinate space without asking for a chunk. */
    public static boolean physicalMapPosition(ServerLevel level, BlockPos position) {
        if (level == null || position == null || level.getServer() == null || !level.getServer().isSameThread() ||
                position.getY() < level.getMinBuildHeight() || position.getY() >= level.getMaxBuildHeight() ||
                !level.getWorldBorder().isWithinBounds(position)) return false;
        try {
            var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
            return container != null && container.getPlot(new ChunkPos(position)) == null;
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    static boolean sameIdentity(Colony first, Colony second) {
        return first != null && second != null && first.id() == second.id() &&
                first.dimension().equals(second.dimension()) && first.owner().equals(second.owner()) &&
                first.ownerTeam() != null && first.ownerTeam().equals(second.ownerTeam());
    }

    /** Overlapping claims must identify the same current FTB team. No war exception applies to editing. */
    static boolean compatibleOverlap(FtbTerritoryAdapter.Status status, UUID ftbTeam, UUID colonyTeam) {
        return colonyTeam != null && (status == FtbTerritoryAdapter.Status.UNCLAIMED ||
                status == FtbTerritoryAdapter.Status.CLAIMED && colonyTeam.equals(ftbTeam));
    }
}
