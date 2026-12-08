package local.cmi.diplomacy;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import dev.ftb.mods.ftbteams.api.TeamRank;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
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
        REQUEST_ALLIANCE(0), ACCEPT_ALLIANCE(1), CANCEL_ALLIANCE(2), DECLARE_HOSTILITY(3), SET_NEUTRAL(4),
        SET_TERRITORIAL_POLICY(5);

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
        STALE_STATE, INVALID_STORED_DATA, RATE_LIMITED, NO_CHANGE, TOO_MANY_TEAMS, CONTRADICTORY_STATE,
        INVALID_SESSION, INVALID_REQUEST_ID, TIMEOUT, INVALID_POLICY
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

    /** Raw property strings are retained except for the one canonical target ID being edited. */
    public record TargetDeclarations(Set<String> allied, Set<String> hostile) {
        public TargetDeclarations {
            allied = allied == null ? Set.of() : Set.copyOf(allied);
            hostile = hostile == null ? Set.of() : Set.copyOf(hostile);
        }
    }

    public record ChangeOutcome(FtbDiplomacyPayloads.ChangeResult result,
                                FtbDiplomacyPayloads.SnapshotResponse snapshot) {}

    public static FtbDiplomacyPayloads.SnapshotResponse snapshot(
            ServerPlayer player, FtbDiplomacyPayloads.SnapshotRequest request) {
        if (player == null || request == null) return snapshotFailure(0L, 0, null, ResultCode.INVALID_TARGET);
        assertServerThread(player);
        ResultCode requestValidation = validateRequest(request.sessionId(), request.requestId());
        if (requestValidation != ResultCode.OK)
            return snapshotFailure(request.sessionId(), request.requestId(), request.openedTeamId(), requestValidation);
        if (!allow(player.getUUID(), false))
            return snapshotFailure(request.sessionId(), request.requestId(), request.openedTeamId(), ResultCode.RATE_LIMITED);
        return buildSnapshot(player, request.sessionId(), request.requestId(), request.openedTeamId());
    }

    public static ChangeOutcome change(ServerPlayer player, FtbDiplomacyPayloads.ChangeRequest request) {
        if (player == null || request == null) {
            return new ChangeOutcome(new FtbDiplomacyPayloads.ChangeResult(
                    sessionId(request), requestId(request), ResultCode.INVALID_TARGET, openedTeamId(request)), null);
        }
        assertServerThread(player);
        ResultCode requestValidation = validateRequest(request.sessionId(), request.requestId());
        if (requestValidation != ResultCode.OK) return outcome(request, requestValidation, null);
        if (!allow(player.getUUID(), true)) {
            return outcome(request, ResultCode.RATE_LIMITED, null);
        }

        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded() || api.getManager() == null) {
            return outcome(request, ResultCode.MANAGER_UNAVAILABLE, null);
        }
        TeamManager manager = api.getManager();
        Collection<Team> teams = manager.getTeams();
        Set<UUID> existing = FtbDiplomacyProperties.validTeamIds(teams);
        Team own = effectiveTeam(manager, player.getUUID());
        if (own == null || !existing.contains(own.getId()) || !isDiplomacyTeam(own, manager, existing))
            return outcome(request, ResultCode.TEAM_CHANGED, null);
        boolean openedTeamMatches = own.getId().equals(request.openedTeamId());
        TeamRank rank = own.getRankForPlayer(player.getUUID());
        boolean officer = rank != null && rank.isOfficerOrBetter();
        if (request.operation() == Operation.SET_TERRITORIAL_POLICY) {
            ResultCode authorization = authorizeTerritorialPolicy(true, openedTeamMatches, officer,
                    own.getId().equals(request.targetTeamId()), request.expectedTerritorialPolicy(),
                    request.requestedTerritorialPolicy());
            if (authorization != ResultCode.OK)
                return outcome(request, authorization, null);
            FtbDiplomacyProperties.TerritorialPolicy current = FtbDiplomacyProperties.territorialPolicy(own);
            ResultCode change = planTerritorialPolicy(current, request.expectedTerritorialPolicy(),
                    request.requestedTerritorialPolicy());
            if (change != ResultCode.OK)
                return outcome(request, change,
                        buildSnapshot(player, request.sessionId(), request.requestId(), own.getId()));
            String storedPolicy = request.requestedTerritorialPolicy().name();
            own.setProperty(FtbDiplomacyProperties.TERRITORIAL_POLICY, storedPolicy);
            own.syncOnePropertyToTeam(FtbDiplomacyProperties.TERRITORIAL_POLICY, storedPolicy);
            return outcome(request, ResultCode.OK,
                    buildSnapshot(player, request.sessionId(), request.requestId(), own.getId()));
        }
        Team target = currentTeam(manager, request.targetTeamId(), existing);
        boolean targetValid = target != null && isDiplomacyTeam(target, manager, existing);
        ResultCode authorization = authorizeChange(true, openedTeamMatches, officer,
                targetValid, target != null && !target.getId().equals(own.getId()), request.operation());
        if (authorization != ResultCode.OK) return outcome(request, authorization, null);

        TeamState ownState = readTeamState(own, existing);
        TeamState targetState = readTeamState(target, existing);

        ExpectedState expected = new ExpectedState(
                ownState.effective().allied().contains(target.getId()),
                ownState.effective().hostile().contains(target.getId()),
                targetState.effective().allied().contains(own.getId()),
                targetState.effective().hostile().contains(own.getId()));
        ChangePlan plan = planChange(new Declarations(ownState.effective().allied(), ownState.effective().hostile()), target.getId(), request.operation(),
                expected, new ExpectedState(request.expectedOwnAlliance(), request.expectedOwnHostility(),
                        request.expectedTargetAlliance(), request.expectedTargetHostility()));
        if (!plan.accepted()) return outcome(request, plan.result(),
                buildSnapshot(player, request.sessionId(), request.requestId(), own.getId()));

        // Preserve obsolete/malformed raw values for every other relation while replacing this target only.
        TargetDeclarations updated = updateTargetDeclarations(ownState.rawAllied(), ownState.rawHostile(),
                target.getId(), plan.declarations());
        own.setProperty(FtbDiplomacyProperties.ALLIED_TEAMS, updated.allied());
        own.setProperty(FtbDiplomacyProperties.HOSTILE_TEAMS, updated.hostile());
        own.syncOnePropertyToTeam(FtbDiplomacyProperties.ALLIED_TEAMS, updated.allied());
        own.syncOnePropertyToTeam(FtbDiplomacyProperties.HOSTILE_TEAMS, updated.hostile());

        return outcome(request, ResultCode.OK,
                buildSnapshot(player, request.sessionId(), request.requestId(), own.getId()));
    }

    static ResultCode validateRequest(long sessionId, int requestId) {
        if (sessionId <= 0L) return ResultCode.INVALID_SESSION;
        if (requestId <= 0 || requestId > FtbDiplomacyPayloads.MAX_REQUEST_ID)
            return ResultCode.INVALID_REQUEST_ID;
        return ResultCode.OK;
    }

    /** Target-scoped persistence helper; unrelated raw entries, even stale ones, are retained unchanged. */
    static TargetDeclarations updateTargetDeclarations(Collection<String> rawAllied, Collection<String> rawHostile,
                                                       UUID targetId, Declarations planned) {
        if (targetId == null || planned == null) return new TargetDeclarations(rawAllied == null ? Set.of() : Set.copyOf(rawAllied),
                rawHostile == null ? Set.of() : Set.copyOf(rawHostile));
        String target = targetId.toString();
        Set<String> allied = new LinkedHashSet<>(rawAllied == null ? Set.of() : rawAllied);
        Set<String> hostile = new LinkedHashSet<>(rawHostile == null ? Set.of() : rawHostile);
        allied.remove(target);
        hostile.remove(target);
        if (planned.allied().contains(targetId)) allied.add(target);
        if (planned.hostile().contains(targetId)) hostile.add(target);
        return new TargetDeclarations(allied, hostile);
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

    /** Policy changes can target only the authenticated player's current team, never another team. */
    static ResultCode authorizeTerritorialPolicy(boolean managerLoaded, boolean openedTeamMatches,
                                                  boolean officerOrOwner, boolean targetIsCurrentTeam,
                                                  FtbDiplomacyProperties.TerritorialPolicy expected,
                                                  FtbDiplomacyProperties.TerritorialPolicy requested) {
        if (!managerLoaded) return ResultCode.MANAGER_UNAVAILABLE;
        if (!openedTeamMatches) return ResultCode.TEAM_CHANGED;
        if (!officerOrOwner) return ResultCode.PERMISSION_DENIED;
        if (!targetIsCurrentTeam) return ResultCode.INVALID_TARGET;
        if (expected == null || requested == null) return ResultCode.INVALID_POLICY;
        return ResultCode.OK;
    }

    static ResultCode planTerritorialPolicy(FtbDiplomacyProperties.TerritorialPolicy current,
                                             FtbDiplomacyProperties.TerritorialPolicy expected,
                                             FtbDiplomacyProperties.TerritorialPolicy requested) {
        if (current == null || expected == null || requested == null) return ResultCode.INVALID_POLICY;
        if (current != expected) return ResultCode.STALE_STATE;
        return current == requested ? ResultCode.NO_CHANGE : ResultCode.OK;
    }

    /** Pure change planner used by production before any FTB property is persisted. */
    static ChangePlan planChange(Declarations own, UUID targetId, Operation operation,
                                 ExpectedState actual, ExpectedState expected) {
        if (own == null || targetId == null || operation == null)
            return new ChangePlan(ResultCode.INVALID_OPERATION, own);
        if (operation == Operation.SET_TERRITORIAL_POLICY)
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
            case SET_TERRITORIAL_POLICY -> {
                return new ChangePlan(ResultCode.INVALID_OPERATION, own);
            }
        }
        return new ChangePlan(ResultCode.OK, new Declarations(allies, hostiles));
    }

    private static FtbDiplomacyPayloads.SnapshotResponse buildSnapshot(ServerPlayer player, long sessionId,
                                                                      int requestId, UUID openedTeamId) {
        if (player == null || openedTeamId == null)
            return snapshotFailure(sessionId, requestId, openedTeamId, ResultCode.INVALID_TARGET);
        FTBTeamsAPI.API api = FTBTeamsAPI.api();
        if (api == null || !api.isManagerLoaded() || api.getManager() == null)
            return snapshotFailure(sessionId, requestId, openedTeamId, ResultCode.MANAGER_UNAVAILABLE);

        TeamManager manager = api.getManager();
        Collection<Team> allTeams = manager.getTeams();
        Set<UUID> existing = FtbDiplomacyProperties.validTeamIds(allTeams);
        Team own = effectiveTeam(manager, player.getUUID());
        if (own == null || !existing.contains(own.getId()) || !isDiplomacyTeam(own, manager, existing))
            return snapshotFailure(sessionId, requestId, openedTeamId, ResultCode.TEAM_CHANGED);
        if (!own.getId().equals(openedTeamId))
            return snapshotFailure(sessionId, requestId, openedTeamId, ResultCode.TEAM_CHANGED);

        TeamState ownState = readTeamState(own, existing);
        TeamRank rank = own.getRankForPlayer(player.getUUID());
        boolean canEdit = rank != null && rank.isOfficerOrBetter();

        List<Team> visibleTeams = allTeams.stream()
                .filter(team -> isDiplomacyTeam(team, manager, existing) && !team.getId().equals(own.getId()))
                .sorted(Comparator.comparing(team -> plainName(team.getName().getString()), String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (visibleTeams.size() > MAX_VISIBLE_TEAMS)
            return snapshotFailure(sessionId, requestId, openedTeamId, ResultCode.TOO_MANY_TEAMS);

        List<FtbDiplomacyPayloads.TeamEntry> entries = new ArrayList<>(visibleTeams.size());
        for (Team candidate : visibleTeams) {
            Team target = currentTeam(manager, candidate.getId(), existing);
            if (!isDiplomacyTeam(target, manager, existing)) continue;
            TeamState targetState = readTeamState(target, existing);
            FtbDiplomacyProperties.Declarations ours = ownState.effective();
            FtbDiplomacyProperties.Declarations theirs = targetState.effective();
            boolean ownAlliance = ours.allied().contains(target.getId());
            boolean ownHostility = ours.hostile().contains(target.getId());
            boolean targetAlliance = theirs.allied().contains(own.getId());
            boolean targetHostility = theirs.hostile().contains(own.getId());
            boolean contradictory = ours.contradictory().contains(target.getId()) ||
                    theirs.contradictory().contains(own.getId()) ||
                    ((ownAlliance || targetAlliance) && (ownHostility || targetHostility));
            UUID targetOwner = target.getOwner();
            Relation relation = targetOwner == null ? Relation.UNKNOWN :
                    FtbDiplomacyAdapter.resolve(player.getUUID(), targetOwner, manager, existing);
            entries.add(new FtbDiplomacyPayloads.TeamEntry(target.getId(), plainName(target.getName().getString()),
                    relation, ownAlliance, ownHostility, targetAlliance, targetHostility, contradictory));
        }
        return new FtbDiplomacyPayloads.SnapshotResponse(sessionId, requestId, openedTeamId, ResultCode.OK, canEdit,
                plainName(own.getName().getString()), FtbDiplomacyProperties.territorialPolicy(own), entries);
    }

    private static TeamState readTeamState(Team team, Set<UUID> existing) {
        Set<String> rawAllied = team.getProperty(FtbDiplomacyProperties.ALLIED_TEAMS);
        Set<String> rawHostile = team.getProperty(FtbDiplomacyProperties.HOSTILE_TEAMS);
        Set<String> safeAllied = rawAllied == null ? Set.of() : Set.copyOf(rawAllied);
        Set<String> safeHostile = rawHostile == null ? Set.of() : Set.copyOf(rawHostile);
        FtbDiplomacyProperties.Declarations effective = FtbDiplomacyProperties.normalize(
                safeAllied, safeHostile, team.getId(), existing);
        return new TeamState(effective, safeAllied, safeHostile);
    }

    /** Teams shown and accepted as targets use one effective-player-faction predicate. */
    static boolean isDiplomacyTeam(Team team, TeamManager manager, Set<UUID> existing) {
        if (team == null || manager == null || team.getId() == null || existing == null) return false;
        boolean valid = team.isValid() && existing.contains(team.getId());
        boolean serverTeam = team.isServerTeam();
        boolean partyTeam = team.isPartyTeam();
        boolean playerTeam = team.isPlayerTeam();
        if (!valid || serverTeam) return false;
        if (partyTeam) return diplomacyTeamCandidate(true, false, true, playerTeam, false);
        if (!playerTeam || team.getOwner() == null) return false;
        Team effective = effectiveTeam(manager, team.getOwner());
        boolean ownerUsesThisTeam = effective != null && team.getId().equals(effective.getId());
        return diplomacyTeamCandidate(valid, serverTeam, partyTeam, playerTeam, ownerUsesThisTeam);
    }

    static boolean diplomacyTeamCandidate(boolean valid, boolean serverTeam, boolean partyTeam,
                                          boolean playerTeam, boolean ownerUsesThisTeam) {
        if (!valid || serverTeam) return false;
        return partyTeam || (playerTeam && ownerUsesThisTeam);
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
        return new ChangeOutcome(new FtbDiplomacyPayloads.ChangeResult(request.sessionId(), request.requestId(),
                result, request.openedTeamId()), snapshot);
    }

    private static FtbDiplomacyPayloads.SnapshotResponse snapshotFailure(long sessionId, int requestId,
                                                                         UUID openedTeam, ResultCode result) {
        return new FtbDiplomacyPayloads.SnapshotResponse(sessionId, requestId, openedTeam, result, false, "",
                FtbDiplomacyProperties.TerritorialPolicy.WARNING, List.of());
    }

    private static int requestId(FtbDiplomacyPayloads.ChangeRequest request) {
        return request == null ? 0 : request.requestId();
    }

    private static long sessionId(FtbDiplomacyPayloads.ChangeRequest request) {
        return request == null ? 0L : request.sessionId();
    }

    private static UUID openedTeamId(FtbDiplomacyPayloads.ChangeRequest request) {
        return request == null ? null : request.openedTeamId();
    }

    private record TeamState(FtbDiplomacyProperties.Declarations effective,
                             Set<String> rawAllied, Set<String> rawHostile) {}
    private static final class RateWindow { private long lastSnapshot; private long lastChange; }
}
