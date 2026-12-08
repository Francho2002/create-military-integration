package local.cmi.diplomacy.network;

import local.cmi.diplomacy.FtbDiplomacyService;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Common registration for client-to-server requests. Clientbound handlers are registered client-side only. */
public final class FtbDiplomacyNetwork {
    private FtbDiplomacyNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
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
    }
}
