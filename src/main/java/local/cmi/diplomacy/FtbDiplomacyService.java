package local.cmi.diplomacy;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import dev.ftb.mods.ftbteams.api.TeamRank;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import local.cmi.core.Relation;
import local.cmi.diplomacy.network.FtbDiplomacyPayloads;
import net.minecraft.server.level.ServerPlayer;

/** Server-authoritative operations over the native FTB Teams property store. */
public final class FtbDiplomacyService {
    public static final int MAX_VISIBLE_TEAMS = 256;
    private static final long SNAPSHOT_RATE_NANOS = 500_000_000L;
    private static final long CHANGE_RATE_NANOS = 500_000_000L;
    private static final Map<UUID, RateWindow> RATE_LIMITS = new ConcurrentHashMap<>();

    private FtbDiplomacyService() {}

    public enum Operation {
        REQUEST_ALLIANCE(0), ACCEPT_ALLIANCE(1), CANCEL_ALLIANCE(2), DECLARE_HOSTILITY(3), SET_NEUTRAL(4);

        private final int wireId;
        Operation(int wireId) { this.wireId = wireId; }
        public int wireId() { return wireId; }
        public static Operation fromWire(int wireId) {
            for (Operation operation : values()) if (operation.wireId == wireId) return operation;
            return null;
        }
    }

    public enum ResultCode {
        OK, MANAGER_UNAVAILABLE, TEAM_CHANGED, PERMISSION_DENIED, INVALID_TARGET, INVALID_OPERATION,
        STALE_STATE, INVALID_STORED_DATA, RATE_LIMITED, NO_CHANGE, TOO_MANY_TEAMS, CONTRADICTORY_STATE
    }

    public record ExpectedState(boolean ownAlliance, boolean ownHostility,
                                boolean targetAlliance, boolean targetHostility) {}

    /** Immutable, validated declaration sets for one FTB team. */
    public record Declarations(Set<UUID> allied, Set<UUID> hostile) {
        public Declarations {
            allied = allied == null ? Set.of() : Set.copyOf(allied);
            hostile = hostile == null ? Set.of() : Set.copyOf(hostile);
        }
    }

    public record ChangePlan(ResultCode result, Declarations declarations) {
        public boolean accepted() { return result == ResultCode.OK; }
    }

    public record ChangeOutcome(FtbDiplomacyPayloads.ChangeResult result,
                                FtbDiplomacyPayloads.SnapshotResponse snapshot) {}

    public static FtbDiplomacyPayloads.SnapshotResponse snapshot(
            ServerPlayer player, FtbDiplomacyPayloads.SnapshotRequest request) {
        if (player == null || request == null) return snapshotFailure(null, ResultCode.INVALID_TARGET);
        assertServerThread(player);
        if (!allow(player.getUUID(), false))
            return snapshotFailure(request.openedTeamId(), ResultCode.RATE_LIMITED);
        return buildSnapshot(player, request.openedTeamId());
    }

    public static ChangeOutcome change(ServerPlayer player, FtbDiplomacyPayloads.ChangeRequest request) {
        if (player == null || request == null) {
            return new ChangeOutcome(new FtbDiplomacyPayloads.ChangeResult(
                    requestId(request), ResultCode.INVALID_TARGET, openedTeamId(request)), null);
        }
        assertServerThread(player);
        if (!allow(player.getUUID(), true)) {
            return new ChangeOutcome(new FtbDiplomacyPayloads.ChangeResult(request.requestId(),
                    ResultCode.RATE_LIMITED, request.openedTeamId()), null);
        }

        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded() || api.getManager() == null) {
            return outcome(request, ResultCode.MANAGER_UNAVAILABLE, null);
        }
        TeamManager manager = api.getManager();
        Collection<Team> teams = manager.getTeams();
        Set<UUID> existing = FtbDiplomacyProperties.validTeamIds(teams);
        Team own = effectiveTeam(manager, player.getUUID());
        if (own == null || !existing.contains(own.getId()))
            return outcome(request, ResultCode.TEAM_CHANGED, null);
        boolean openedTeamMatches = own.getId().equals(request.openedTeamId());
        TeamRank rank = own.getRankForPlayer(player.getUUID());
        boolean officer = rank != null && rank.isOfficerOrBetter();
        Team target = currentTeam(manager, request.targetTeamId(), existing);
        boolean targetValid = target != null && target.isPartyTeam();
        ResultCode authorization = authorizeChange(true, openedTeamMatches, officer,
                targetValid, target != null && !target.getId().equals(own.getId()), request.operation());
        if (authorization != ResultCode.OK) return outcome(request, authorization, null);

        TeamState ownState = strictDeclarations(own, existing);
        TeamState targetState = strictDeclarations(target, existing);
        if (!ownState.valid() || !targetState.valid())
            return outcome(request, ResultCode.INVALID_STORED_DATA, buildSnapshot(player, own.getId()));

        ExpectedState expected = new ExpectedState(
                ownState.declarations().allied().contains(target.getId()),
                ownState.declarations().hostile().contains(target.getId()),
                targetState.declarations().allied().contains(own.getId()),
                targetState.declarations().hostile().contains(own.getId()));
        ChangePlan plan = planChange(ownState.declarations(), target.getId(), request.operation(),
                expected, new ExpectedState(request.expectedOwnAlliance(), request.expectedOwnHostility(),
                        request.expectedTargetAlliance(), request.expectedTargetHostility()));
        if (!plan.accepted()) return outcome(request, plan.result(), buildSnapshot(player, own.getId()));

        // Only this one target UUID is changed. All other validated declarations are preserved verbatim.
        Set<String> alliedValues = canonicalStrings(plan.declarations().allied());
        Set<String> hostileValues = canonicalStrings(plan.declarations().hostile());
        own.setProperty(FtbDiplomacyProperties.ALLIED_TEAMS, alliedValues);
        own.setProperty(FtbDiplomacyProperties.HOSTILE_TEAMS, hostileValues);
        own.syncOnePropertyToTeam(FtbDiplomacyProperties.ALLIED_TEAMS, alliedValues);
        own.syncOnePropertyToTeam(FtbDiplomacyProperties.HOSTILE_TEAMS, hostileValues);

        return outcome(request, ResultCode.OK, buildSnapshot(player, own.getId()));
    }

    /** Shared server-side authorization gate used by the network service and deterministic regression suite. */
    static ResultCode authorizeChange(boolean managerLoaded, boolean openedTeamMatches, boolean officerOrOwner,
                                      boolean targetValid, boolean targetDifferent, Operation operation) {
        if (!managerLoaded) return ResultCode.MANAGER_UNAVAILABLE;
        if (!openedTeamMatches) return ResultCode.TEAM_CHANGED;
        if (!officerOrOwner) return ResultCode.PERMISSION_DENIED;
        if (!targetValid || !targetDifferent) return ResultCode.INVALID_TARGET;
        if (operation == null) return ResultCode.INVALID_OPERATION;
        return ResultCode.OK;
    }

    /** Pure change planner used by production before any FTB property is persisted. */
    static ChangePlan planChange(Declarations own, UUID targetId, Operation operation,
                                 ExpectedState actual, ExpectedState expected) {
        if (own == null || targetId == null || operation == null)
            return new ChangePlan(ResultCode.INVALID_OPERATION, own);
        if (actual == null || expected == null || !actual.equals(expected))
            return new ChangePlan(ResultCode.STALE_STATE, own);

        Set<UUID> allies = new LinkedHashSet<>(own.allied());
        Set<UUID> hostiles = new LinkedHashSet<>(own.hostile());
        boolean ownAlly = allies.contains(targetId);
        boolean ownHostile = hostiles.contains(targetId);
        // The target-side state was read and validated by the service, then compared optimistically above.
        boolean targetAlly = actual.targetAlliance();

        switch (operation) {
            case REQUEST_ALLIANCE -> {
                if (ownAlly && !ownHostile) return new ChangePlan(ResultCode.NO_CHANGE, own);
                allies.add(targetId);
                hostiles.remove(targetId);
            }
            case ACCEPT_ALLIANCE -> {
                if (!targetAlly) return new ChangePlan(ResultCode.STALE_STATE, own);
                if (actual.targetHostility()) return new ChangePlan(ResultCode.CONTRADICTORY_STATE, own);
                if (ownAlly && !ownHostile) return new ChangePlan(ResultCode.NO_CHANGE, own);
                allies.add(targetId);
                hostiles.remove(targetId);
            }
            case CANCEL_ALLIANCE -> {
                if (!ownAlly) return new ChangePlan(ResultCode.NO_CHANGE, own);
                allies.remove(targetId);
            }
            case DECLARE_HOSTILITY -> {
                if (ownHostile && !ownAlly) return new ChangePlan(ResultCode.NO_CHANGE, own);
                allies.remove(targetId);
                hostiles.add(targetId);
            }
            case SET_NEUTRAL -> {
                if (!ownAlly && !ownHostile) return new ChangePlan(ResultCode.NO_CHANGE, own);
                allies.remove(targetId);
                hostiles.remove(targetId);
            }
        }
        return new ChangePlan(ResultCode.OK, new Declarations(allies, hostiles));
    }

    private static FtbDiplomacyPayloads.SnapshotResponse buildSnapshot(ServerPlayer player, UUID openedTeamId) {
        if (player == null || openedTeamId == null)
            return snapshotFailure(openedTeamId, ResultCode.INVALID_TARGET);
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded() || api.getManager() == null)
            return snapshotFailure(openedTeamId, ResultCode.MANAGER_UNAVAILABLE);

        TeamManager manager = api.getManager();
        Collection<Team> allTeams = manager.getTeams();
        Set<UUID> existing = FtbDiplomacyProperties.validTeamIds(allTeams);
        Team own = effectiveTeam(manager, player.getUUID());
        if (own == null || !existing.contains(own.getId()))
            return snapshotFailure(openedTeamId, ResultCode.TEAM_CHANGED);
        if (!own.getId().equals(openedTeamId))
            return snapshotFailure(openedTeamId, ResultCode.TEAM_CHANGED);

        TeamState ownState = strictDeclarations(own, existing);
        if (!ownState.valid()) return snapshotFailure(openedTeamId, ResultCode.INVALID_STORED_DATA);
        TeamRank rank = own.getRankForPlayer(player.getUUID());
        boolean canEdit = rank != null && rank.isOfficerOrBetter();

        List<Team> visibleTeams = allTeams.stream()
                .filter(team -> team != null && team.isValid() && team.isPartyTeam() &&
                        team.getId() != null && !team.getId().equals(own.getId()))
                .sorted(Comparator.comparing(team -> plainName(team.getName().getString()), String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (visibleTeams.size() > MAX_VISIBLE_TEAMS)
            return snapshotFailure(openedTeamId, ResultCode.TOO_MANY_TEAMS);

        List<FtbDiplomacyPayloads.TeamEntry> entries = new ArrayList<>(visibleTeams.size());
        for (Team candidate : visibleTeams) {
            Team target = currentTeam(manager, candidate.getId(), existing);
            if (target == null || !target.isPartyTeam()) continue;
            TeamState targetState = strictDeclarations(target, existing);
            if (!targetState.valid()) return snapshotFailure(openedTeamId, ResultCode.INVALID_STORED_DATA);
            Declarations ours = ownState.declarations();
            Declarations theirs = targetState.declarations();
            boolean ownAlliance = ours.allied().contains(target.getId());
            boolean ownHostility = ours.hostile().contains(target.getId());
            boolean targetAlliance = theirs.allied().contains(own.getId());
            boolean targetHostility = theirs.hostile().contains(own.getId());
            boolean contradictory = (ownAlliance && ownHostility) || (targetAlliance && targetHostility) ||
                    ((ownAlliance || targetAlliance) && (ownHostility || targetHostility));
            UUID targetOwner = target.getOwner();
            Relation relation = targetOwner == null ? Relation.UNKNOWN :
                    FtbDiplomacyAdapter.resolve(player.getUUID(), targetOwner, manager, existing);
            entries.add(new FtbDiplomacyPayloads.TeamEntry(target.getId(), plainName(target.getName().getString()),
                    relation, ownAlliance, ownHostility, targetAlliance, targetHostility, contradictory));
        }
        return new FtbDiplomacyPayloads.SnapshotResponse(openedTeamId, ResultCode.OK, canEdit,
                plainName(own.getName().getString()), entries);
    }

    private static Team effectiveTeam(TeamManager manager, UUID playerId) {
        var mapped = manager.getTeamForPlayerID(playerId);
        if (mapped == null || mapped.isEmpty() || mapped.get().getId() == null || !mapped.get().isValid()) return null;
        return currentTeam(manager, mapped.get().getId(), null);
    }

    private static Team currentTeam(TeamManager manager, UUID id, Set<UUID> existing) {
        if (manager == null || id == null || (existing != null && !existing.contains(id))) return null;
        var current = manager.getTeamByID(id);
        if (current == null || current.isEmpty()) return null;
        Team team = current.get();
        return team.isValid() && id.equals(team.getId()) ? team : null;
    }

    private static TeamState strictDeclarations(Team team, Set<UUID> existing) {
        if (team == null || team.getId() == null || existing == null || !existing.contains(team.getId()))
            return new TeamState(false, new Declarations(Set.of(), Set.of()));
        Set<String> rawAllies = team.getProperty(FtbDiplomacyProperties.ALLIED_TEAMS);
        Set<String> rawHostiles = team.getProperty(FtbDiplomacyProperties.HOSTILE_TEAMS);
        if (rawAllies == null || rawHostiles == null) return new TeamState(false, new Declarations(Set.of(), Set.of()));
        Set<UUID> allies = parseStrict(rawAllies, team.getId(), existing);
        Set<UUID> hostiles = parseStrict(rawHostiles, team.getId(), existing);
        if (allies == null || hostiles == null) return new TeamState(false, new Declarations(Set.of(), Set.of()));
        return new TeamState(true, new Declarations(allies, hostiles));
    }

    private static Set<UUID> parseStrict(Collection<String> raw, UUID ownId, Set<UUID> existing) {
        Set<UUID> parsed = new HashSet<>();
        for (String value : raw) {
            UUID id = FtbDiplomacyProperties.parseCanonicalUuid(value);
            if (id == null || id.equals(ownId) || !existing.contains(id) || !parsed.add(id)) return null;
        }
        return Set.copyOf(parsed);
    }

    private static Set<String> canonicalStrings(Set<UUID> ids) {
        Set<String> sorted = new LinkedHashSet<>();
        ids.stream().map(UUID::toString).sorted().forEach(sorted::add);
        return Collections.unmodifiableSet(sorted);
    }

    private static String plainName(String input) {
        if (input == null) return "";
        StringBuilder cleaned = new StringBuilder();
        for (int offset = 0; offset < input.length();) {
            int codePoint = input.codePointAt(offset);
            int chars = Character.charCount(codePoint);
            if (!Character.isISOControl(codePoint) && cleaned.length() + chars <= 64) cleaned.appendCodePoint(codePoint);
            offset += chars;
        }
        return cleaned.toString().trim();
    }

    private static boolean allow(UUID playerId, boolean modification) {
        long now = System.nanoTime();
        RateWindow window = RATE_LIMITS.computeIfAbsent(playerId, ignored -> new RateWindow());
        synchronized (window) {
            long previous = modification ? window.lastChange : window.lastSnapshot;
            long interval = modification ? CHANGE_RATE_NANOS : SNAPSHOT_RATE_NANOS;
            if (previous != 0L && now - previous < interval) return false;
            if (modification) window.lastChange = now; else window.lastSnapshot = now;
            return true;
        }
    }

    private static void assertServerThread(ServerPlayer player) {
        if (player.getServer() == null || !player.getServer().isSameThread())
            throw new IllegalStateException("FTB diplomacy access off server thread");
    }

    public static void clearRateLimit(UUID playerId) { if (playerId != null) RATE_LIMITS.remove(playerId); }
    public static void clearRateLimits() { RATE_LIMITS.clear(); }

    private static ChangeOutcome outcome(FtbDiplomacyPayloads.ChangeRequest request, ResultCode result,
                                         FtbDiplomacyPayloads.SnapshotResponse snapshot) {
        return new ChangeOutcome(new FtbDiplomacyPayloads.ChangeResult(request.requestId(), result,
                request.openedTeamId()), snapshot);
    }

    private static FtbDiplomacyPayloads.SnapshotResponse snapshotFailure(UUID openedTeam, ResultCode result) {
        return new FtbDiplomacyPayloads.SnapshotResponse(openedTeam, result, false, "", List.of());
    }

    private static int requestId(FtbDiplomacyPayloads.ChangeRequest request) {
        return request == null ? 0 : Math.max(0, Math.min(1_000_000, request.requestId()));
    }

    private static UUID openedTeamId(FtbDiplomacyPayloads.ChangeRequest request) {
        return request == null ? null : request.openedTeamId();
    }

    private record TeamState(boolean valid, Declarations declarations) {}
    private static final class RateWindow { private long lastSnapshot; private long lastChange; }
}
