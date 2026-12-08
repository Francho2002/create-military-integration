package local.cmi.client.diplomacy;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import local.cmi.CreateMilitaryIntegration;
import local.cmi.diplomacy.FtbDiplomacyService;
import local.cmi.diplomacy.network.FtbDiplomacyPayloads;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Client-only registration and transient screen state. No authority is stored on the client. */
@SuppressWarnings("removal")
@EventBusSubscriber(modid = CreateMilitaryIntegration.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FtbDiplomacyClient {
    private static final AtomicInteger REQUEST_IDS = new AtomicInteger();
    private static volatile FtbDiplomacyPayloads.SnapshotResponse snapshot;
    private static volatile FtbDiplomacyPayloads.ChangeResult lastResult;
    private static volatile long stateRevision;

    private FtbDiplomacyClient() {}

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToClient(FtbDiplomacyPayloads.SnapshotResponse.TYPE,
                        FtbDiplomacyPayloads.SnapshotResponse.CODEC,
                        (payload, context) -> context.enqueueWork(() -> receive(payload)))
                .playToClient(FtbDiplomacyPayloads.ChangeResult.TYPE,
                        FtbDiplomacyPayloads.ChangeResult.CODEC,
                        (payload, context) -> context.enqueueWork(() -> receive(payload)));
    }

    public static UUID currentTeamId() {
        var api = FTBTeamsAPI.api();
        if (api == null) return null;
        var manager = api.getClientManager();
        if (manager == null || manager.selfTeam() == null) return null;
        return manager.selfTeam().getId();
    }

    public static void open(UUID openedTeamId) {
        snapshot = null;
        lastResult = null;
        stateRevision++;
        PacketDistributor.sendToServer(new FtbDiplomacyPayloads.SnapshotRequest(openedTeamId));
    }

    public static int nextRequestId() {
        return REQUEST_IDS.updateAndGet(value -> value >= FtbDiplomacyPayloads.MAX_REQUEST_ID ? 1 : value + 1);
    }

    public static void submit(FtbDiplomacyPayloads.ChangeRequest request) {
        lastResult = null;
        stateRevision++;
        PacketDistributor.sendToServer(request);
    }

    public static FtbDiplomacyPayloads.SnapshotResponse snapshot(UUID openedTeamId) {
        FtbDiplomacyPayloads.SnapshotResponse current = snapshot;
        return current != null && openedTeamId.equals(current.openedTeamId()) ? current : null;
    }

    public static FtbDiplomacyPayloads.ChangeResult result(int requestId) {
        FtbDiplomacyPayloads.ChangeResult current = lastResult;
        return current != null && current.requestId() == requestId ? current : null;
    }

    public static long revision() { return stateRevision; }

    private static void receive(FtbDiplomacyPayloads.SnapshotResponse payload) {
        snapshot = payload;
        stateRevision++;
    }

    private static void receive(FtbDiplomacyPayloads.ChangeResult payload) {
        lastResult = payload;
        stateRevision++;
    }
}
