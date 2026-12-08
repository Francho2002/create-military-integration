package local.cmi.client.diplomacy;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import local.cmi.diplomacy.FtbDiplomacyService;
import local.cmi.diplomacy.network.FtbDiplomacyClientDispatch;
import local.cmi.diplomacy.network.FtbDiplomacyPayloads;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client-only transient view state; server remains the sole authority for diplomacy. */
public final class FtbDiplomacyClient {
    private static final AtomicInteger REQUEST_IDS = new AtomicInteger();
    private static final AtomicLong SESSION_IDS = new AtomicLong();
    private static volatile long activeSessionId;
    private static volatile UUID activeTeamId;
    private static volatile int latestSnapshotRequestId;
    private static volatile int pendingChangeRequestId;
    private static volatile FtbDiplomacyPayloads.SnapshotResponse snapshot;
    private static volatile FtbDiplomacyPayloads.ChangeResult lastResult;
    private static volatile long stateRevision;

    private FtbDiplomacyClient() {}

    public static UUID currentTeamId() {
        var api = FTBTeamsAPI.api();
        if (api == null) return null;
        var manager = api.getClientManager();
        if (manager == null || manager.selfTeam() == null) return null;
        return manager.selfTeam().getId();
    }

    /** Opens a unique screen session and sends the separately-marked initial request. */
    public static long open(UUID openedTeamId) {
        if (openedTeamId == null) return 0L;
        FtbDiplomacyClientDispatch.install(FtbDiplomacyClient::receiveSnapshot,
                FtbDiplomacyClient::receiveChangeResult);
        long sessionId = SESSION_IDS.updateAndGet(value -> value == Long.MAX_VALUE ? 1L : value + 1L);
        activeSessionId = sessionId;
        activeTeamId = openedTeamId;
        latestSnapshotRequestId = 0;
        pendingChangeRequestId = 0;
        snapshot = null;
        lastResult = null;
        stateRevision++;
        sendSnapshot(sessionId, openedTeamId, true);
        return sessionId;
    }

    public static boolean refresh(long sessionId, UUID openedTeamId) {
        if (!isActive(sessionId, openedTeamId) || !canStartChange(pendingChangeRequestId)) return false;
        sendSnapshot(sessionId, openedTeamId, false);
        return true;
    }

    public static boolean submit(FtbDiplomacyPayloads.ChangeRequest request) {
        if (request == null || !isActive(request.sessionId(), request.openedTeamId()) ||
                !canStartChange(pendingChangeRequestId) || request.requestId() <= 0 ||
                request.requestId() > FtbDiplomacyPayloads.MAX_REQUEST_ID) return false;
        pendingChangeRequestId = request.requestId();
        lastResult = null;
        stateRevision++;
        PacketDistributor.sendToServer(request);
        return true;
    }

    public static FtbDiplomacyPayloads.SnapshotResponse snapshot(long sessionId, UUID openedTeamId) {
        FtbDiplomacyPayloads.SnapshotResponse current = snapshot;
        return isActive(sessionId, openedTeamId) && current != null &&
                current.sessionId() == sessionId && current.openedTeamId().equals(openedTeamId) ? current : null;
    }

    public static FtbDiplomacyPayloads.ChangeResult result(long sessionId, UUID openedTeamId, int requestId) {
        FtbDiplomacyPayloads.ChangeResult current = lastResult;
        return isActive(sessionId, openedTeamId) && current != null && current.sessionId() == sessionId &&
                openedTeamId.equals(current.openedTeamId()) &&
                current.requestId() == requestId ? current : null;
    }

    public static boolean pending(long sessionId) {
        return activeSessionId == sessionId && pendingChangeRequestId != 0;
    }

    public static long revision() { return stateRevision; }

    static boolean canStartChange(int pendingRequestId) { return pendingRequestId == 0; }

    static boolean acceptsSnapshot(long activeSession, UUID activeTeam, int latestSnapshotRequest,
                                   FtbDiplomacyPayloads.SnapshotResponse payload) {
        return payload != null && activeSession > 0 && activeSession == payload.sessionId() &&
                activeTeam != null && activeTeam.equals(payload.openedTeamId()) &&
                payload.requestId() == latestSnapshotRequest;
    }

    static boolean acceptsChangeResult(long activeSession, UUID activeTeam, int pendingRequest,
                                       FtbDiplomacyPayloads.ChangeResult payload) {
        return payload != null && activeSession > 0 && activeSession == payload.sessionId() &&
                activeTeam != null && activeTeam.equals(payload.openedTeamId()) && pendingRequest != 0 &&
                pendingRequest == payload.requestId();
    }

    public static int nextRequestId() {
        return REQUEST_IDS.updateAndGet(value -> value >= FtbDiplomacyPayloads.MAX_REQUEST_ID ? 1 : value + 1);
    }

    public static void timeout(long sessionId, int requestId) {
        if (activeSessionId != sessionId || pendingChangeRequestId != requestId || activeTeamId == null) return;
        lastResult = new FtbDiplomacyPayloads.ChangeResult(sessionId, requestId,
                FtbDiplomacyService.ResultCode.TIMEOUT, activeTeamId);
        pendingChangeRequestId = 0;
        stateRevision++;
        refresh(sessionId, activeTeamId);
    }

    public static void close(long sessionId) {
        if (activeSessionId != sessionId) return;
        activeSessionId = 0L;
        activeTeamId = null;
        latestSnapshotRequestId = 0;
        pendingChangeRequestId = 0;
        snapshot = null;
        lastResult = null;
        stateRevision++;
        FtbDiplomacyClientDispatch.clear();
    }

    public static void disconnect() {
        activeSessionId = 0L;
        activeTeamId = null;
        latestSnapshotRequestId = 0;
        pendingChangeRequestId = 0;
        snapshot = null;
        lastResult = null;
        stateRevision++;
        FtbDiplomacyClientDispatch.clear();
    }

    private static void sendSnapshot(long sessionId, UUID openedTeamId, boolean initialOpen) {
        int requestId = nextRequestId();
        latestSnapshotRequestId = requestId;
        PacketDistributor.sendToServer(new FtbDiplomacyPayloads.SnapshotRequest(
                sessionId, openedTeamId, requestId, initialOpen));
    }

    private static boolean isActive(long sessionId, UUID openedTeamId) {
        return sessionId > 0L && sessionId == activeSessionId && openedTeamId != null && openedTeamId.equals(activeTeamId);
    }

    private static void receiveSnapshot(FtbDiplomacyPayloads.SnapshotResponse payload) {
        if (!acceptsSnapshot(activeSessionId, activeTeamId, latestSnapshotRequestId, payload)) return;
        snapshot = payload;
        stateRevision++;
    }

    private static void receiveChangeResult(FtbDiplomacyPayloads.ChangeResult payload) {
        if (!acceptsChangeResult(activeSessionId, activeTeamId, pendingChangeRequestId, payload)) return;
        lastResult = payload;
        pendingChangeRequestId = 0;
        stateRevision++;
        // A separate, newly-correlated snapshot prevents an operation's delayed response from
        // replacing state fetched after the operation completed (or timed out).
        refresh(activeSessionId, activeTeamId);
    }
}
