package local.cmi.diplomacy;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.Team;
import java.util.Objects;
import java.util.UUID;
import local.cmi.core.Actor;
import local.cmi.core.BoundedWarningLimiter;
import local.cmi.core.Relation;
import local.cmi.core.SableOwnershipAdapter;
import local.cmi.core.MountedBlockReference;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Read-only FTB Chunks authority. Missing or indeterminate data is always restrictive. */
public final class FtbTerritoryAdapter {
    private static final double MAX_HORIZONTAL_COORDINATE = 30_000_000.0;
    private static final long WARNING_INTERVAL_MILLIS = 60_000L;
    private static final int MAX_WARNING_KEYS = 1_024;
    private static final BoundedWarningLimiter<WarningKey> LAST_WARNINGS =
            new BoundedWarningLimiter<>(MAX_WARNING_KEYS, WARNING_INTERVAL_MILLIS);

    private FtbTerritoryAdapter() {}

    public enum Status {
        UNCLAIMED, CLAIMED, CLAIMED_IDENTITY_UNKNOWN, MANAGER_UNAVAILABLE,
        CHUNK_UNLOADED, INVALID_POSITION, INVALID_RECORD
    }

    /** Action-specific FTB permissions are deliberately not interchangeable. */
    public enum Action { GENERAL, PVP, EXPLOSION_TERRAIN }

    private record WarningKey(String dimension, UUID territoryTeam, UUID intruderTeam) {}

    public record Territory(Status status, UUID teamId, Team team, boolean teamMember, boolean ally,
                            boolean allowPvp, boolean canExplosionsDamageTerrain) {
        public Territory {
            Objects.requireNonNull(status);
            if (status != Status.CLAIMED) {
                teamId = null;
                team = null;
                teamMember = false;
                ally = false;
                allowPvp = false;
                canExplosionsDamageTerrain = false;
            }
        }

        static Territory state(Status status) {
            return new Territory(status, null, null, false, false, false, false);
        }
    }

    /** Two actor-specific views of one already-loaded physical claim; one manager lookup. */
    public record TerritoryPair(Territory first, Territory second) {
        public TerritoryPair {
            Objects.requireNonNull(first);
            Objects.requireNonNull(second);
        }
    }

    /** Resolve only the already-loaded physical world chunk at this position. */
    public static Territory resolve(ServerLevel level, Vec3 position, UUID actorOwner) {
        if (level == null) return Territory.state(Status.INVALID_POSITION);
        if (level.getServer() == null || !level.getServer().isSameThread())
            return Territory.state(Status.MANAGER_UNAVAILABLE);
        BlockPos block = validatedBlockPos(position, level.getMinBuildHeight(), level.getMaxBuildHeight());
        return resolve(level, block, actorOwner);
    }

    /** Resolve an already-validated physical position without changing dimensions or loading chunks. */
    public static Territory resolve(ServerLevel level, BlockPos block, UUID actorOwner) {
        if (level == null) return Territory.state(Status.INVALID_POSITION);
        if (level.getServer() == null || !level.getServer().isSameThread())
            return Territory.state(Status.MANAGER_UNAVAILABLE);
        if (!validBlockPosition(level, block))
            return Territory.state(Status.INVALID_POSITION);
        if (!level.hasChunkAt(block)) return Territory.state(Status.CHUNK_UNLOADED);
        if (!MountedBlockReference.isPhysicalWorldPosition(level, block)) return Territory.state(Status.INVALID_POSITION);
        try {
            FTBChunksAPI.API api = FTBChunksAPI.api();
            return lookup(api, level.dimension(), new ChunkPos(block), true, actorOwner);
        } catch (RuntimeException unavailable) {
            return Territory.state(Status.MANAGER_UNAVAILABLE);
        }
    }

    /** Resolve both owner-specific views of one physical chunk with a single FTB Chunks read. */
    public static TerritoryPair resolvePair(ServerLevel level, Vec3 position,
                                             UUID firstOwner, UUID secondOwner) {
        if (level == null) return statePair(Status.INVALID_POSITION);
        if (level.getServer() == null || !level.getServer().isSameThread())
            return statePair(Status.MANAGER_UNAVAILABLE);
        BlockPos block = validatedBlockPos(position, level.getMinBuildHeight(), level.getMaxBuildHeight());
        return resolvePair(level, block, firstOwner, secondOwner);
    }

    public static TerritoryPair resolvePair(ServerLevel level, BlockPos block,
                                             UUID firstOwner, UUID secondOwner) {
        if (level == null || !validBlockPosition(level, block))
            return statePair(Status.INVALID_POSITION);
        if (level.getServer() == null || !level.getServer().isSameThread())
            return statePair(Status.MANAGER_UNAVAILABLE);
        if (!level.hasChunkAt(block)) return statePair(Status.CHUNK_UNLOADED);
        if (!MountedBlockReference.isPhysicalWorldPosition(level, block)) return statePair(Status.INVALID_POSITION);
        try {
            return lookupPair(FTBChunksAPI.api(), level.dimension(), new ChunkPos(block), true,
                    firstOwner, secondOwner);
        } catch (RuntimeException unavailable) {
            return statePair(Status.MANAGER_UNAVAILABLE);
        }
    }

    /** Bounded, dimension-specific lookup seam; used by production and deterministic API-proxy tests. */
    static Territory lookup(FTBChunksAPI.API api, ResourceKey<Level> dimension, ChunkPos chunkPos,
                            boolean alreadyLoaded, UUID actorOwner) {
        return lookupPair(api, dimension, chunkPos, alreadyLoaded, actorOwner, null).first();
    }

    /** Bounded pair lookup seam, shared by combat decisions and deterministic API-proxy tests. */
    static TerritoryPair lookupPair(FTBChunksAPI.API api, ResourceKey<Level> dimension, ChunkPos chunkPos,
                                    boolean alreadyLoaded, UUID firstOwner, UUID secondOwner) {
        if (dimension == null || chunkPos == null) return statePair(Status.INVALID_POSITION);
        if (!alreadyLoaded) return statePair(Status.CHUNK_UNLOADED);
        final ClaimedChunkManager manager;
        try {
            if (api == null || !api.isManagerLoaded()) return statePair(Status.MANAGER_UNAVAILABLE);
            manager = api.getManager();
        } catch (RuntimeException unavailable) {
            return statePair(Status.MANAGER_UNAVAILABLE);
        }
        if (manager == null) return statePair(Status.MANAGER_UNAVAILABLE);

        ChunkDimPos expected = new ChunkDimPos(dimension, chunkPos);
        final ClaimedChunk claimed;
        try {
            claimed = manager.getChunk(expected);
        } catch (RuntimeException unavailable) {
            return statePair(Status.INVALID_RECORD);
        }
        if (claimed == null) return statePair(Status.UNCLAIMED);

        try {
            ChunkDimPos actual = claimed.getPos();
            if (actual == null || !dimension.equals(actual.dimension()) ||
                    actual.x() != chunkPos.x || actual.z() != chunkPos.z)
                return statePair(Status.INVALID_RECORD);
            ChunkTeamData data = claimed.getTeamData();
            Team team = data == null ? null : data.getTeam();
            if (team == null || team.getId() == null || !team.isValid())
                return statePair(Status.CLAIMED_IDENTITY_UNKNOWN);
            Territory first = forOwner(data, team, team.getId(), firstOwner);
            Territory second = Objects.equals(firstOwner, secondOwner)
                    ? first : forOwner(data, team, team.getId(), secondOwner);
            return new TerritoryPair(first, second);
        } catch (RuntimeException unavailable) {
            return statePair(Status.CLAIMED_IDENTITY_UNKNOWN);
        }
    }

    private static Territory forOwner(ChunkTeamData data, Team team, UUID territoryTeamId, UUID owner) {
        boolean member = owner != null && data.isTeamMember(owner);
        boolean ally = owner != null && data.isAlly(owner);
        return new Territory(Status.CLAIMED, territoryTeamId, team, member, ally,
                data.allowPVP(), data.canExplosionsDamageTerrain());
    }

    private static TerritoryPair statePair(Status status) {
        Territory state = Territory.state(status);
        return new TerritoryPair(state, state);
    }

    private static boolean validBlockPosition(ServerLevel level, BlockPos block) {
        return level != null && block != null && block.getY() >= level.getMinBuildHeight() &&
                block.getY() < level.getMaxBuildHeight() && level.getWorldBorder().isWithinBounds(block);
    }

    /** Fails closed for any territory status or action whose authority cannot be established. */
    public static boolean isProtected(ServerLevel level, Actor actor, Vec3 position, Action action) {
        return isProtected(level, actor, position, action, false);
    }

    /** Explosion exception is gated by the caller's authenticated, current explosion context. */
    public static boolean isProtectedExplosion(ServerLevel level, Actor actor, Vec3 position,
                                               boolean accreditedExplosion) {
        return isProtected(level, actor, position, Action.EXPLOSION_TERRAIN, accreditedExplosion);
    }

    private static boolean isProtected(ServerLevel level, Actor actor, Vec3 position, Action action,
                                       boolean accreditedExplosion) {
        if (actor == null || action == null) return true;
        Territory territory = resolve(level, position, actor.owner());
        if (action == Action.EXPLOSION_TERRAIN) {
            boolean reciprocalWar = accreditedExplosion && allowsWarException(territory, actor.owner()) &&
                    FtbDiplomacyAdapter.isReciprocalWar(actor.owner(), territory.team());
            boolean physicalPositionValid = validatedBlockPos(position, level.getMinBuildHeight(),
                    level.getMaxBuildHeight()) != null;
            boolean structuralAuthorization = allowsStructuralWarDamage(territory, actor.owner(),
                    accreditedExplosion, true, physicalPositionValid, reciprocalWar);
            return protectsExplosion(territory, structuralAuthorization);
        }
        return isProtected(territory, actor.owner(), action);
    }

    /** Evaluate an already-resolved FTB claim without a second FTB Chunks manager lookup. */
    public static boolean isProtected(Territory territory, UUID actorOwner, Action action) {
        if (territory == null || action == null) return true;
        if (action == Action.EXPLOSION_TERRAIN) return protectsExplosion(territory, false);
        Relation relation = Relation.UNKNOWN;
        if (territory.status() == Status.CLAIMED && actorOwner != null) {
            try { relation = FtbDiplomacyAdapter.resolve(actorOwner, territory.team()); }
            catch (RuntimeException unavailable) { relation = Relation.UNKNOWN; }
        }
        return protects(territory, relation, action, false);
    }

    /**
     * The single action-scoped contract for structural damage during reciprocal war.
     * Combat and corridor transit decisions are deliberately not accepted as evidence here.
     */
    public static boolean allowsStructuralWarDamage(Territory territory, UUID attackerOwner,
            boolean accreditedAction, boolean dimensionMatches, boolean physicalPositionValid,
            boolean reciprocalWar) {
        return accreditedAction && dimensionMatches && physicalPositionValid && reciprocalWar &&
                allowsWarException(territory, attackerOwner);
    }

    /** Pure gate for the narrow exception that permits an authorized shot to cross its owner's claim. */
    public static boolean allowsOwnClaimTransit(Territory territory, boolean actorIdentityConfirmed,
            boolean targetCurrentlyAuthorized, boolean effectiveMember, boolean independentProtection) {
        return territory != null && territory.status() == Status.CLAIMED && territory.teamId() != null &&
                territory.teamMember() && actorIdentityConfirmed && targetCurrentlyAuthorized &&
                effectiveMember && !independentProtection;
    }

    /**
     * Context-only defensive authority. It permits combat against a currently hostile attacker
     * only while a confirmed intruder is physically inside the defender's own current claim.
     * It does not change Relation, authorize structural damage, or persist diplomacy.
     */
    public static boolean allowsDefensiveCombat(ServerLevel level, Actor defender, Actor hostile,
                                                Vec3 intruderPhysicalPosition) {
        if (level == null || defender == null || hostile == null || defender.owner() == null || hostile.owner() == null ||
                defender.owner().equals(hostile.owner()) || level.getServer() == null ||
                !level.getServer().isSameThread()) return false;
        final boolean confirmedIdentity;
        try {
            confirmedIdentity = confirmedSableActor(level, defender) && confirmedSableActor(level, hostile);
        } catch (RuntimeException unavailable) {
            return false;
        }
        // Both actor-specific FTB views are resolved at the intruder's physical position. In
        // particular, the defender's position must never keep this authorization alive after
        // the intruder leaves the claimed chunk.
        Territory defenderView = resolve(level, intruderPhysicalPosition, defender.owner());
        Territory intruderView = resolve(level, intruderPhysicalPosition, hostile.owner());
        boolean ownEffectiveTeam = defenderView.status() == Status.CLAIMED &&
                FtbDiplomacyAdapter.isEffectiveMemberOf(defender.owner(), defenderView.teamId());
        boolean incomingHostility = defenderView.status() == Status.CLAIMED &&
                FtbDiplomacyAdapter.hasDirectedHostility(hostile.owner(), defenderView.team());
        Relation intruderRelation = Relation.UNKNOWN;
        if (intruderView.status() == Status.CLAIMED) {
            try {
                intruderRelation = FtbDiplomacyAdapter.resolve(hostile.owner(), intruderView.team());
            } catch (RuntimeException unavailable) {
                return false;
            }
        }
        FtbDiplomacyProperties.TerritorialPolicy policy = defenderView.status() == Status.CLAIMED ?
                FtbDiplomacyAdapter.territorialPolicy(defenderView.teamId()) :
                FtbDiplomacyProperties.TerritorialPolicy.WARNING;
        return defensiveCombatDecision(defenderView, intruderView, defender.owner(), hostile.owner(),
                confirmedIdentity, ownEffectiveTeam, intruderRelation, incomingHostility, policy);
    }

    /**
     * Reuses the same defensive policy after CombatServices has resolved the current target and
     * pair facts once. This overload performs no world lookup and cannot authorize structural damage.
     */
    public static boolean allowsDefensiveCombat(Territory defenderView, Territory intruderView,
                                                Actor defender, Actor hostile, boolean confirmedIdentity,
                                                FtbDiplomacyAdapter.PairAssessment pair,
                                                FtbDiplomacyProperties.TerritorialPolicy policy) {
        if (defender == null || hostile == null || defender.owner() == null || hostile.owner() == null ||
                pair == null || !pair.available() || pair.contradictory()) return false;
        boolean ownEffectiveTeam = defenderView != null && defenderView.status() == Status.CLAIMED &&
                pair.observerTeamId() != null && pair.observerTeamId().equals(defenderView.teamId());
        return defensiveCombatDecision(defenderView, intruderView, defender.owner(), hostile.owner(),
                confirmedIdentity, ownEffectiveTeam, pair.targetRelation(),
                pair.targetDirectedHostility(), policy);
    }

    /** Classifies an actor relative to the physical claimed territory it currently occupies. */
    public static OperationalState classifyOperational(ServerLevel level, Actor actor, Vec3 physicalPosition) {
        if (level == null || actor == null || actor.owner() == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !confirmedSableActor(level, actor)) return OperationalState.UNKNOWN;
        Territory territory = resolve(level, physicalPosition, actor.owner());
        if (territory.status() == Status.UNCLAIMED) return OperationalState.NEUTRAL;
        if (territory.status() != Status.CLAIMED) return OperationalState.UNKNOWN;

        Relation relation;
        try { relation = FtbDiplomacyAdapter.resolve(actor.owner(), territory.team()); }
        catch (RuntimeException unavailable) { return OperationalState.UNKNOWN; }
        boolean reciprocalWar = FtbDiplomacyAdapter.isReciprocalWar(actor.owner(), territory.team());
        boolean directedHostility = FtbDiplomacyAdapter.hasDirectedHostility(actor.owner(), territory.team());
        FtbDiplomacyProperties.TerritorialPolicy policy =
                FtbDiplomacyAdapter.territorialPolicy(territory.teamId());
        OperationalState state = classifyOperational(territory, relation, reciprocalWar, directedHostility, policy);
        if (state == OperationalState.HOSTILE_INTRUDER && policy == FtbDiplomacyProperties.TerritorialPolicy.WARNING)
            notifyIncursion(level, territory, actor.owner());
        return state;
    }

    /** Pure operational-state policy shared with production and deterministic regression tests. */
    static OperationalState classifyOperational(Territory territory, Relation relation, boolean reciprocalWar,
                                                 boolean directedHostility,
                                                 FtbDiplomacyProperties.TerritorialPolicy policy) {
        if (territory == null || relation == null) return OperationalState.UNKNOWN;
        if (territory.status() == Status.UNCLAIMED) return OperationalState.NEUTRAL;
        if (territory.status() != Status.CLAIMED) return OperationalState.UNKNOWN;
        if (territory.teamMember() || territory.ally() || relation == Relation.FRIEND)
            return OperationalState.FRIENDLY;
        if (reciprocalWar) return OperationalState.ENEMY;
        FtbDiplomacyProperties.TerritorialPolicy effectivePolicy = policy == null ?
                FtbDiplomacyProperties.TerritorialPolicy.WARNING : policy;
        if (directedHostility && effectivePolicy != FtbDiplomacyProperties.TerritorialPolicy.OPEN)
            return OperationalState.HOSTILE_INTRUDER;
        return relation == Relation.UNKNOWN ? OperationalState.UNKNOWN : OperationalState.NEUTRAL;
    }

    private static void notifyIncursion(ServerLevel level, Territory territory, UUID intruderOwner) {
        if (level == null || territory == null || territory.team() == null || intruderOwner == null) return;
        UUID intruderTeam = null;
        try {
            var api = dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api();
            if (api != null && api.isManagerLoaded() && api.getManager() != null) {
                var effective = api.getManager().getTeamForPlayerID(intruderOwner);
                if (effective != null && effective.isPresent()) intruderTeam = effective.get().getId();
            }
        } catch (RuntimeException ignored) {
            return;
        }
        notifyIncursionTeam(level, territory, intruderTeam);
    }

    /** Existing operational consumers call this only for their freshly evaluated decision. */
    public static void notifyIncursionIfWarning(ServerLevel level, Territory territory,
            UUID intruderTeamId, OperationalState state,
            FtbDiplomacyProperties.TerritorialPolicy policy) {
        if (!warningRequired(state, policy)) return;
        notifyIncursionTeam(level, territory, intruderTeamId);
    }

    public static boolean warningRequired(OperationalState state,
            FtbDiplomacyProperties.TerritorialPolicy policy) {
        return state == OperationalState.HOSTILE_INTRUDER &&
                policy == FtbDiplomacyProperties.TerritorialPolicy.WARNING;
    }

    private static void notifyIncursionTeam(ServerLevel level, Territory territory, UUID intruderTeam) {
        if (level == null || territory == null || territory.team() == null ||
                intruderTeam == null || territory.teamId() == null) return;
        notifyIncursionTeam(level, territory.teamId(), territory.team(), intruderTeam);
    }

    /** Send the same bounded warning for a colony's current FTB team, without creating an FTB claim. */
    static void notifyColonyIncursion(ServerLevel level, UUID territoryTeam, UUID intruderTeam,
            OperationalState state, FtbDiplomacyProperties.TerritorialPolicy policy) {
        if (level == null || territoryTeam == null || intruderTeam == null ||
                territoryTeam.equals(intruderTeam) || !warningRequired(state, policy)) return;
        try {
            var api = dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api();
            if (api == null || !api.isManagerLoaded() || api.getManager() == null) return;
            Team team = api.getManager().getTeamByID(territoryTeam).orElse(null);
            if (team != null && team.isValid() && territoryTeam.equals(team.getId()))
                notifyIncursionTeam(level, territoryTeam, team, intruderTeam);
        } catch (RuntimeException unavailable) { /* No notification without a current team. */ }
    }

    private static void notifyIncursionTeam(ServerLevel level, UUID territoryTeam, Team team, UUID intruderTeam) {
        WarningKey key = new WarningKey(level.dimension().location().toString(), territoryTeam, intruderTeam);
        long now = System.currentTimeMillis();
        if (!LAST_WARNINGS.tryAcquire(key, now)) return;
        Component message = Component.translatable("cmi.territory.warning", team.getName());
        try {
            for (var member : team.getOnlineMembers()) member.sendSystemMessage(message);
        } catch (RuntimeException unavailable) {
            // The operational classification remains valid even if FTB's notification view is unavailable.
        }
    }

    static boolean warningDue(Long previous, long now) {
        return previous == null || (now >= previous && now - previous >= WARNING_INTERVAL_MILLIS);
    }

    public static void clearWarnings() { LAST_WARNINGS.clear(); }

    private static boolean confirmedSableActor(ServerLevel level, Actor actor) {
        if (actor == null || actor.owner() == null) return false;
        if (actor.platform() == null) return true;
        SableOwnershipAdapter.Resolution ownership = SableOwnershipAdapter.resolve(level, actor.platform());
        return ownership != null && ownership.confirmed() && actor.owner().equals(ownership.playerId());
    }

    /** Pure decision core shared with the contextual runtime method and deterministic tests. */
    static boolean defensiveCombatDecision(Territory defenderView, Territory intruderView,
                                           UUID defenderOwner, UUID intruderOwner,
                                           boolean confirmedIdentity, boolean ownEffectiveTeam,
                                           Relation intruderRelation, boolean incomingHostility,
                                           FtbDiplomacyProperties.TerritorialPolicy policy) {
        return defenderView != null && intruderView != null &&
                defenderView.status() == Status.CLAIMED && intruderView.status() == Status.CLAIMED &&
                defenderView.teamId() != null && defenderView.teamId().equals(intruderView.teamId()) &&
                defenderOwner != null && intruderOwner != null && !defenderOwner.equals(intruderOwner) &&
                confirmedIdentity && ownEffectiveTeam && defenderView.teamMember() &&
                !intruderView.teamMember() && !intruderView.ally() && intruderRelation == Relation.ENEMY &&
                incomingHostility && policy == FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE;
    }

    /** Pure policy core called by isProtected and covered by deterministic regression tests. */
    static boolean protects(Territory territory, Relation relation, Action action) {
        return protects(territory, relation, action, false);
    }

    /** Pure policy core: hostility is directed for combat, but terrain damage requires bilateral war. */
    static boolean protects(Territory territory, Relation relation, Action action, boolean reciprocalWar) {
        if (territory == null || action == null) return true;
        if (territory.status() == Status.UNCLAIMED) return false;
        if (territory.status() != Status.CLAIMED) return true;
        if (territory.teamMember() || territory.ally()) return true;
        return switch (action) {
            case GENERAL -> relation != Relation.ENEMY;
            case PVP -> relation != Relation.ENEMY || !territory.allowPvp();
            case EXPLOSION_TERRAIN -> relation != Relation.ENEMY || !reciprocalWar;
        };
    }

    static boolean protectsExplosion(Territory territory, boolean reciprocalWar) {
        if (territory == null) return true;
        if (territory.status() == Status.UNCLAIMED) return false;
        if (territory.status() != Status.CLAIMED) return true;
        return territory.teamMember() || territory.ally() || !reciprocalWar;
    }

    /** Native explosions get no CMI war exception; MineColonies remains an independent protection. */
    static boolean protectsNativeExplosion(Territory territory, boolean mineColoniesProtected) {
        return mineColoniesProtected || territory == null || territory.status() != Status.UNCLAIMED;
    }

    /** Claimed territory may use the exception only for a current, distinct, reciprocal war. */
    static boolean allowsWarException(Territory territory, UUID attackerOwner) {
        return territory != null && territory.status() == Status.CLAIMED && attackerOwner != null &&
                territory.teamId() != null &&
                !territory.teamMember() && !territory.ally();
    }

    public static BlockPos validatedBlockPos(Vec3 position, int minBuildHeight, int maxBuildHeight) {
        if (position == null || !Double.isFinite(position.x) || !Double.isFinite(position.y) ||
                !Double.isFinite(position.z) || Math.abs(position.x) >= MAX_HORIZONTAL_COORDINATE ||
                Math.abs(position.z) >= MAX_HORIZONTAL_COORDINATE || position.y < minBuildHeight ||
                position.y >= maxBuildHeight) return null;
        BlockPos block = BlockPos.containing(position);
        if (block.getY() < minBuildHeight || block.getY() >= maxBuildHeight ||
                Math.abs((long) block.getX()) >= MAX_HORIZONTAL_COORDINATE ||
                Math.abs((long) block.getZ()) >= MAX_HORIZONTAL_COORDINATE) return null;
        return block;
    }
}
