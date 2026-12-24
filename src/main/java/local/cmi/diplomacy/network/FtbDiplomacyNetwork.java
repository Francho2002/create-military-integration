package local.cmi.diplomacy.network;

import local.cmi.diplomacy.FtbDiplomacyService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Common registration of both payload directions without a link to client or GUI classes. */
public final class FtbDiplomacyNetwork {
    /** Bump when a payload schema changes so incompatible peers fail negotiation. */
    public static final String PROTOCOL_VERSION = "4";

    private FtbDiplomacyNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(ColonyMapPayloads.Request.TYPE, ColonyMapPayloads.Request.CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        var snapshot = ColonyMapService.snapshot(player);
                        if (snapshot != null) context.reply(snapshot);
                    }
                }));
        registrar.playToClient(ColonyMapPayloads.Response.TYPE, ColonyMapPayloads.Response.CODEC, (payload, context) ->
                context.enqueueWork(() -> ColonyMapClientDispatch.accept(payload)));
        registrar.playToServer(FtbDiplomacyPayloads.SnapshotRequest.TYPE,
                FtbDiplomacyPayloads.SnapshotRequest.CODEC, (payload, context) ->
                        context.enqueueWork(() -> {
                            if (context.player() instanceof ServerPlayer player)
                                context.reply(FtbDiplomacyService.snapshot(player, payload));
                        }));
        registrar.playToServer(FtbDiplomacyPayloads.ChangeRequest.TYPE,
                FtbDiplomacyPayloads.ChangeRequest.CODEC, (payload, context) ->
                        context.enqueueWork(() -> {
                            if (!(context.player() instanceof ServerPlayer player)) return;
                            FtbDiplomacyService.ChangeOutcome outcome = FtbDiplomacyService.change(player, payload);
                            context.reply(outcome.result());
                            if (outcome.snapshot() != null) context.reply(outcome.snapshot());
                        }));
        registrar.playToClient(FtbDiplomacyPayloads.SnapshotResponse.TYPE,
                FtbDiplomacyPayloads.SnapshotResponse.CODEC, (payload, context) ->
                        context.enqueueWork(() -> FtbDiplomacyClientDispatch.dispatch(payload)));
        registrar.playToClient(FtbDiplomacyPayloads.ChangeResult.TYPE,
                FtbDiplomacyPayloads.ChangeResult.CODEC, (payload, context) ->
                        context.enqueueWork(() -> FtbDiplomacyClientDispatch.dispatch(payload)));
    }
}
