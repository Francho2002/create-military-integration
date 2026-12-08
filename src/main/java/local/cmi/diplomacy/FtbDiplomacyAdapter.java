package local.cmi.diplomacy;

import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import dev.ftb.mods.ftbteams.api.TeamRank;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import local.cmi.core.Relation;

/** Resolves diplomacy from each owner's current effective FTB team without a separate cache. */
public final class FtbDiplomacyAdapter {
    private FtbDiplomacyAdapter() {}

    public static Relation resolve(UUID observerOwner, UUID targetOwner) {
        return assessPair(observerOwner, targetOwner).observerRelation();
    }

    /**
     * Fresh read-only diplomacy facts for one owner pair. Direct FTB ID lookups avoid rebuilding
     * the complete team list for a combat decision; declarations are normalized only against
     * these two current team IDs.
     */
    public static PairAssessment assessPair(UUID observerOwner, UUID targetOwner) {
        if (observerOwner == null || targetOwner == null) return PairAssessment.unavailable();
        if (observerOwner.equals(targetOwner))
            return new PairAssessment(true, null, null, Relation.FRIEND, Relation.FRIEND,
                    false, false, false, true, false);
        try {
            FTBTeamsAPI.API api = FTBTeamsAPI.api();
            if (api == null || !api.isManagerLoaded()) return PairAssessment.unavailable();
            TeamManager manager = api.getManager();
            if (manager == null) return PairAssessment.unavailable();
            Team observer = effectiveTeam(manager, observerOwner);
            Team target = effectiveTeam(manager, targetOwner);
            if (observer == null || target == null) return PairAssessment.unavailable();

            boolean sameEffectiveTeam = observer.getId().equals(target.getId()) ||
                    manager.arePlayersInSameTeam(observerOwner, targetOwner);
            if (sameEffectiveTeam)
                return new PairAssessment(true, observer.getId(), target.getId(), Relation.FRIEND,
                        Relation.FRIEND, false, false, false, true, false);

            Set<UUID> relevantTeams = Set.of(observer.getId(), target.getId());
            TeamSnapshot observerSnapshot = snapshot(observer, targetOwner, manager, relevantTeams);
            TeamSnapshot targetSnapshot = snapshot(target, observerOwner, manager, relevantTeams);
            Relation observerRelation = resolveSnapshots(observerOwner, targetOwner, true, false,
                    observerSnapshot, targetSnapshot, relevantTeams);
            Relation targetRelation = resolveTeamRelations(target.getId(), observer.getId(),
                    targetSnapshot, observerSnapshot);
            boolean observerHostility = hasDirectedHostility(observer.getId(), target.getId(),
                    observerSnapshot, targetSnapshot);
            boolean targetHostility = hasDirectedHostility(target.getId(), observer.getId(),
                    targetSnapshot, observerSnapshot);
            boolean war = isReciprocalWar(observer.getId(), target.getId(), observerSnapshot, targetSnapshot);
            return new PairAssessment(true, observer.getId(), target.getId(), observerRelation, targetRelation,
                    observerHostility, targetHostility, war, false,
                    contradictoryPair(observer.getId(), target.getId(), observerSnapshot, targetSnapshot));
        } catch (RuntimeException unavailable) {
            return PairAssessment.unavailable();
        }
    }

    /** Resolve against the stable FTB team that owns a claim, never by substituting its current leader. */
    public static Relation resolve(UUID observerOwner, Team territorialTeam) {
        if (observerOwner == null || territorialTeam == null || territorialTeam.getId() == null ||
                !territorialTeam.isValid()) return Relation.UNKNOWN;
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded()) return Relation.UNKNOWN;
        TeamManager manager = api.getManager();
        if (manager == null) return Relation.UNKNOWN;
        Team observer = effectiveTeam(manager, observerOwner);
        Team target = currentTeam(manager, territorialTeam.getId());
        if (observer == null || target == null) return Relation.UNKNOWN;
        if (observer.getId().equals(target.getId())) return Relation.FRIEND;
        Set<UUID> existingTeams = Set.of(observer.getId(), target.getId());

        FtbDiplomacyProperties.Declarations ours = FtbDiplomacyProperties.read(observer, manager, existingTeams);
        FtbDiplomacyProperties.Declarations theirs = FtbDiplomacyProperties.read(target, manager, existingTeams);
        TeamSnapshot observerSnapshot = new TeamSnapshot(observer.getId(), observer.isValid(), ours.allied(),
                ours.hostile(), ours.contradictory(), false);
        // A direct native Ally rank on the territorial team is evidence about this player, not its leader.
        boolean nativeAlly = target.getRankForPlayer(observerOwner) == TeamRank.ALLY;
        TeamSnapshot targetSnapshot = new TeamSnapshot(target.getId(), target.isValid(), theirs.allied(),
                theirs.hostile(), theirs.contradictory(), nativeAlly);
        return resolveTeamRelations(observer.getId(), target.getId(), observerSnapshot, targetSnapshot);
    }

    /**
     * A structural war is stricter than the directed ENEMY relation: both current teams must
     * have declared each other hostile, with no native ally, alliance, or relevant conflict.
     */
    public static boolean isReciprocalWar(UUID attackerOwner, Team territorialTeam) {
        try {
            return reciprocalWarCurrent(attackerOwner, territorialTeam);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static boolean reciprocalWarCurrent(UUID attackerOwner, Team territorialTeam) {
        if (attackerOwner == null || territorialTeam == null || territorialTeam.getId() == null ||
                !territorialTeam.isValid()) return false;
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded()) return false;
        TeamManager manager = api.getManager();
        if (manager == null) return false;
        Team attacker = effectiveTeam(manager, attackerOwner);
        Team territorial = currentTeam(manager, territorialTeam.getId());
        if (attacker == null || territorial == null || attacker.getId().equals(territorial.getId())) return false;
        Set<UUID> relevantTeams = Set.of(attacker.getId(), territorial.getId());

        // Only declarations between these two current teams affect this query. Direct ID lookups
        // avoid rebuilding every FTB team for each affected chunk of a large explosion.
        FtbDiplomacyProperties.Declarations attackerDeclarations = declarationsFor(attacker, relevantTeams);
        FtbDiplomacyProperties.Declarations territoryDeclarations = declarationsFor(territorial, relevantTeams);
        TeamSnapshot attackerSnapshot = new TeamSnapshot(attacker.getId(), attacker.isValid(),
                attackerDeclarations.allied(), attackerDeclarations.hostile(), attackerDeclarations.contradictory(), false);
        // FTB's native Ally rank is player-specific. The authenticated attacker is the relevant player.
        TeamSnapshot territorySnapshot = new TeamSnapshot(territorial.getId(), territorial.isValid(),
                territoryDeclarations.allied(), territoryDeclarations.hostile(), territoryDeclarations.contradictory(),
                territorial.getRankForPlayer(attackerOwner) == TeamRank.ALLY);
        return isReciprocalWar(attacker.getId(), territorial.getId(), attackerSnapshot, territorySnapshot);
    }

    /** Current effective-team membership; no display names or leader substitution are used. */
    public static boolean isEffectiveMemberOf(UUID owner, UUID teamId) {
        if (owner == null || teamId == null) return false;
        try {
            FTBTeamsAPI.API api = FTBTeamsAPI.api();
            if (api == null || !api.isManagerLoaded()) return false;
            TeamManager manager = api.getManager();
            Team effective = manager == null ? null : effectiveTeam(manager, owner);
            return effective != null && teamId.equals(effective.getId());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Current effective team identity, resolved once for a single server-thread operation. */
    public static UUID effectiveTeamId(UUID owner) {
        if (owner == null) return null;
        try {
            FTBTeamsAPI.API api = FTBTeamsAPI.api();
            if (api == null || !api.isManagerLoaded()) return null;
            TeamManager manager = api.getManager();
            Team effective = manager == null ? null : effectiveTeam(manager, owner);
            return effective != null && effective.isValid() ? effective.getId() : null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    /** Read the policy from the current FTB team record on each decision; unavailable data fails to WARNING. */
    public static FtbDiplomacyProperties.TerritorialPolicy territorialPolicy(UUID teamId) {
        if (teamId == null) return FtbDiplomacyProperties.TerritorialPolicy.WARNING;
        try {
            FTBTeamsAPI.API api = FTBTeamsAPI.api();
            if (api == null || !api.isManagerLoaded()) return FtbDiplomacyProperties.TerritorialPolicy.WARNING;
            TeamManager manager = api.getManager();
            Team current = currentTeam(manager, teamId);
            return FtbDiplomacyProperties.territorialPolicy(current);
        } catch (RuntimeException unavailable) {
            return FtbDiplomacyProperties.TerritorialPolicy.WARNING;
        }
    }

    /** Directional hostile declaration, independent from Relation and reciprocal war. */
    public static boolean hasDirectedHostility(UUID declaringOwner, Team defendedTeam) {
        if (declaringOwner == null || defendedTeam == null || defendedTeam.getId() == null ||
                !defendedTeam.isValid()) return false;
        try {
            FTBTeamsAPI.API api = FTBTeamsAPI.api();
            if (api == null || !api.isManagerLoaded()) return false;
            TeamManager manager = api.getManager();
            if (manager == null) return false;
            Team declaring = effectiveTeam(manager, declaringOwner);
            Team defended = currentTeam(manager, defendedTeam.getId());
            if (declaring == null || defended == null || declaring.getId().equals(defended.getId())) return false;
            Set<UUID> relevantTeams = Set.of(declaring.getId(), defended.getId());
            FtbDiplomacyProperties.Declarations declaration = declarationsFor(declaring, relevantTeams);
            FtbDiplomacyProperties.Declarations response = declarationsFor(defended, relevantTeams);
            TeamSnapshot declaringSnapshot = new TeamSnapshot(declaring.getId(), declaring.isValid(),
                    declaration.allied(), declaration.hostile(), declaration.contradictory(), false);
            TeamSnapshot defendedSnapshot = new TeamSnapshot(defended.getId(), defended.isValid(),
                    response.allied(), response.hostile(), response.contradictory(),
                    defended.getRankForPlayer(declaringOwner) == TeamRank.ALLY);
            return hasDirectedHostility(declaring.getId(), defended.getId(), declaringSnapshot, defendedSnapshot);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Whether the effective declaring faction currently directs hostility at this defended team. */
    public static boolean hasDirectedHostility(UUID declaringOwner, UUID defendedTeamId) {
        if (declaringOwner == null || defendedTeamId == null) return false;
        try {
            FTBTeamsAPI.API api = FTBTeamsAPI.api();
            if (api == null || !api.isManagerLoaded()) return false;
            TeamManager manager = api.getManager();
            if (manager == null) return false;
            Team declaring = effectiveTeam(manager, declaringOwner);
            Team defended = currentTeam(manager, defendedTeamId);
            if (declaring == null || defended == null || declaring.getId().equals(defended.getId())) return false;
            Set<UUID> relevantTeams = Set.of(declaring.getId(), defended.getId());
            FtbDiplomacyProperties.Declarations declaration = declarationsFor(declaring, relevantTeams);
            FtbDiplomacyProperties.Declarations response = declarationsFor(defended, relevantTeams);
            TeamSnapshot declaringSnapshot = new TeamSnapshot(declaring.getId(), declaring.isValid(),
                    declaration.allied(), declaration.hostile(), declaration.contradictory(), false);
            TeamSnapshot defendedSnapshot = new TeamSnapshot(defended.getId(), defended.isValid(),
                    response.allied(), response.hostile(), response.contradictory(), false);
            return hasDirectedHostility(declaring.getId(), defended.getId(), declaringSnapshot, defendedSnapshot);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Pure policy core for contextual defensive authorization; it does not alter Relation. */
    static boolean hasDirectedHostility(UUID declaringTeamId, UUID defendedTeamId,
                                        TeamSnapshot declaring, TeamSnapshot defended) {
        if (declaringTeamId == null || defendedTeamId == null || declaringTeamId.equals(defendedTeamId) ||
                declaring == null || defended == null || !declaring.valid() || !defended.valid() ||
                !declaringTeamId.equals(declaring.teamId()) || !defendedTeamId.equals(defended.teamId()) ||
                declaring.nativeAlly() || defended.nativeAlly()) return false;
        boolean allied = declaring.allied().contains(defendedTeamId) || defended.allied().contains(declaringTeamId);
        boolean contradictory = declaring.contradictory().contains(defendedTeamId) ||
                defended.contradictory().contains(declaringTeamId);
        return !allied && !contradictory && declaring.hostile().contains(defendedTeamId);
    }

    /** Pure policy core shared by the runtime query and deterministic regression tests. */
    static boolean isReciprocalWar(UUID attackerTeamId, UUID territoryTeamId,
                                   TeamSnapshot attacker, TeamSnapshot territory) {
        if (attackerTeamId == null || territoryTeamId == null || attackerTeamId.equals(territoryTeamId) ||
                attacker == null || territory == null || !attacker.valid() || !territory.valid() ||
                !attackerTeamId.equals(attacker.teamId()) || !territoryTeamId.equals(territory.teamId())) return false;
        if (attacker.nativeAlly() || territory.nativeAlly()) return false;
        boolean attackerAlliesTerritory = attacker.allied().contains(territoryTeamId);
        boolean territoryAlliesAttacker = territory.allied().contains(attackerTeamId);
        boolean contradictory = attacker.contradictory().contains(territoryTeamId) ||
                territory.contradictory().contains(attackerTeamId);
        if (attackerAlliesTerritory || territoryAlliesAttacker || contradictory) return false;
        return attacker.hostile().contains(territoryTeamId) && territory.hostile().contains(attackerTeamId);
    }

    private static Team currentTeam(TeamManager manager, UUID id) {
        if (manager == null || id == null) return null;
        Optional<Team> current = manager.getTeamByID(id);
        if (current == null || current.isEmpty()) return null;
        Team team = current.get();
        return team != null && team.isValid() && id.equals(team.getId()) ? team : null;
    }

    private static FtbDiplomacyProperties.Declarations declarationsFor(Team team, Set<UUID> relevantTeams) {
        return FtbDiplomacyProperties.normalize(team.getProperty(FtbDiplomacyProperties.ALLIED_TEAMS),
                team.getProperty(FtbDiplomacyProperties.HOSTILE_TEAMS), team.getId(), relevantTeams);
    }

    /** Resolve against one current manager/team snapshot; used by server responses containing many factions. */
    static Relation resolve(UUID observerOwner, UUID targetOwner, TeamManager manager, Set<UUID> existingTeams) {
        if (observerOwner == null || targetOwner == null) return Relation.UNKNOWN;
        if (observerOwner.equals(targetOwner)) return Relation.FRIEND;
        if (manager == null || existingTeams == null) return Relation.UNKNOWN;

        // This API returns the effective party/faction when a player belongs to one.
        Team observer = effectiveTeam(manager, observerOwner);
        Team target = effectiveTeam(manager, targetOwner);
        if (observer == null || target == null) return Relation.UNKNOWN;

        boolean sameEffectiveTeam = observer.getId().equals(target.getId()) ||
                manager.arePlayersInSameTeam(observerOwner, targetOwner);
        TeamSnapshot observerSnapshot = snapshot(observer, targetOwner, manager, existingTeams);
        TeamSnapshot targetSnapshot = snapshot(target, observerOwner, manager, existingTeams);
        return resolveSnapshots(observerOwner, targetOwner, true, sameEffectiveTeam,
                observerSnapshot, targetSnapshot, existingTeams);
    }

    private static Team effectiveTeam(TeamManager manager, UUID owner) {
        Optional<Team> effective = manager.getTeamForPlayerID(owner);
        if (effective == null || effective.isEmpty()) return null;
        Team mapped = effective.get();
        if (mapped == null || !mapped.isValid() || mapped.getId() == null) return null;
        Optional<Team> current = manager.getTeamByID(mapped.getId());
        if (current == null || current.isEmpty()) return null;
        Team team = current.get();
        return team.isValid() && mapped.getId().equals(team.getId()) ? team : null;
    }

    private static TeamSnapshot snapshot(Team team, UUID otherOwner, TeamManager manager, Set<UUID> existingTeams) {
        FtbDiplomacyProperties.Declarations declarations = FtbDiplomacyProperties.read(team, manager, existingTeams);
        return new TeamSnapshot(team.getId(), team.isValid(), declarations.allied(), declarations.hostile(),
                declarations.contradictory(), team.getRankForPlayer(otherOwner) == TeamRank.ALLY);
    }

    /** Pure decision core used by production and deterministic regression fixtures. */
    static Relation resolveSnapshots(UUID observerOwner, UUID targetOwner, boolean managerLoaded,
                                     boolean sameEffectiveTeam, TeamSnapshot observer, TeamSnapshot target,
                                     Set<UUID> existingTeams) {
        if (observerOwner == null || targetOwner == null) return Relation.UNKNOWN;
        if (observerOwner.equals(targetOwner)) return Relation.FRIEND;
        if (!managerLoaded || observer == null || target == null || !observer.valid() || !target.valid() ||
                observer.teamId() == null || target.teamId() == null || existingTeams == null ||
                !existingTeams.contains(observer.teamId()) || !existingTeams.contains(target.teamId()))
            return Relation.UNKNOWN;

        if (sameEffectiveTeam) return Relation.FRIEND;
        return resolveTeamRelations(observer.teamId(), target.teamId(), observer, target);
    }

    /** Shared team-ID policy for player contacts and explicit territorial team identities. */
    static Relation resolveTeamRelations(UUID observerTeamId, UUID targetTeamId,
                                         TeamSnapshot observer, TeamSnapshot target) {
        if (observerTeamId == null || targetTeamId == null || observer == null || target == null ||
                !observer.valid() || !target.valid() || !observerTeamId.equals(observer.teamId()) ||
                !targetTeamId.equals(target.teamId())) return Relation.UNKNOWN;
        if (observerTeamId.equals(targetTeamId)) return Relation.FRIEND;

        // Native FTB allies always outrank CMI declarations. ENEMY is intentionally not interpreted here:
        // it is a player rank, not a team-to-team declaration of war.
        if (observer.nativeAlly() || target.nativeAlly()) return Relation.FRIEND;

        boolean observerAlliesTarget = observer.allied().contains(targetTeamId);
        boolean targetAlliesObserver = target.allied().contains(observerTeamId);
        boolean observerHostileTarget = observer.hostile().contains(targetTeamId);
        boolean targetHostileObserver = target.hostile().contains(observerTeamId);
        boolean contradiction = observer.contradictory().contains(targetTeamId) ||
                target.contradictory().contains(observerTeamId) ||
                ((observerAlliesTarget || targetAlliesObserver) && (observerHostileTarget || targetHostileObserver));
        if (contradiction) return Relation.NEUTRAL;
        if (observerAlliesTarget && targetAlliesObserver) return Relation.FRIEND;
        if (observerHostileTarget) return Relation.ENEMY;
        return Relation.NEUTRAL;
    }

    private static boolean contradictoryPair(UUID observerTeamId, UUID targetTeamId,
                                             TeamSnapshot observer, TeamSnapshot target) {
        if (observerTeamId == null || targetTeamId == null || observer == null || target == null) return true;
        boolean explicit = observer.contradictory().contains(targetTeamId) ||
                target.contradictory().contains(observerTeamId);
        boolean allied = observer.allied().contains(targetTeamId) || target.allied().contains(observerTeamId);
        boolean hostile = observer.hostile().contains(targetTeamId) || target.hostile().contains(observerTeamId);
        return explicit || (allied && hostile);
    }

    public record PairAssessment(boolean available, UUID observerTeamId, UUID targetTeamId,
                                 Relation observerRelation, Relation targetRelation,
                                 boolean observerDirectedHostility, boolean targetDirectedHostility,
                                 boolean reciprocalWar, boolean sameEffectiveTeam, boolean contradictory) {
        public PairAssessment {
            observerRelation = observerRelation == null ? Relation.UNKNOWN : observerRelation;
            targetRelation = targetRelation == null ? Relation.UNKNOWN : targetRelation;
        }

        static PairAssessment unavailable() {
            return new PairAssessment(false, null, null, Relation.UNKNOWN, Relation.UNKNOWN,
                    false, false, false, false, false);
        }
    }

    record TeamSnapshot(UUID teamId, boolean valid, Set<UUID> allied, Set<UUID> hostile,
                        Set<UUID> contradictory, boolean nativeAlly) {
        TeamSnapshot {
            allied = allied == null ? Set.of() : Set.copyOf(allied);
            hostile = hostile == null ? Set.of() : Set.copyOf(hostile);
            contradictory = contradictory == null ? Set.of() : Set.copyOf(contradictory);
        }
    }
}
