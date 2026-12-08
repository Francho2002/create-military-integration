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
        if (observerOwner == null || targetOwner == null) return Relation.UNKNOWN;
        if (observerOwner.equals(targetOwner)) return Relation.FRIEND;
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded()) return Relation.UNKNOWN;
        TeamManager manager = api.getManager();
        if (manager == null) return Relation.UNKNOWN;
        Set<UUID> existingTeams = FtbDiplomacyProperties.validTeamIds(manager.getTeams());
        return resolve(observerOwner, targetOwner, manager, existingTeams);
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

        if (sameEffectiveTeam || observer.teamId().equals(target.teamId())) return Relation.FRIEND;

        // Native FTB allies always outrank CMI declarations. ENEMY is intentionally not interpreted here:
        // it is a player rank, not a team-to-team declaration of war.
        if (observer.nativeAlly() || target.nativeAlly())
            return Relation.FRIEND;

        boolean observerAlliesTarget = observer.allied().contains(target.teamId());
        boolean targetAlliesObserver = target.allied().contains(observer.teamId());
        boolean observerHostileTarget = observer.hostile().contains(target.teamId());
        boolean targetHostileObserver = target.hostile().contains(observer.teamId());
        boolean contradiction = observer.contradictory().contains(target.teamId()) ||
                target.contradictory().contains(observer.teamId()) ||
                ((observerAlliesTarget || targetAlliesObserver) && (observerHostileTarget || targetHostileObserver));
        if (contradiction) return Relation.NEUTRAL;
        if (observerAlliesTarget && targetAlliesObserver) return Relation.FRIEND;
        if (observerHostileTarget) return Relation.ENEMY;
        return Relation.NEUTRAL;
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
