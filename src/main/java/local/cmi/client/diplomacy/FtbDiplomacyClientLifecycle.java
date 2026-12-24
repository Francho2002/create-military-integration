package local.cmi.client.diplomacy;

import local.cmi.CreateMilitaryIntegration;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Client-only lifecycle cleanup for transient diplomacy sessions. */
@SuppressWarnings("removal")
@EventBusSubscriber(modid = CreateMilitaryIntegration.ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class FtbDiplomacyClientLifecycle {
    private FtbDiplomacyClientLifecycle() {}

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        FtbDiplomacyClient.disconnect();
        ColonyMapClient.clear();
    }

    @SubscribeEvent
    public static void clientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        ColonyMapClient.tick();
    }
}
