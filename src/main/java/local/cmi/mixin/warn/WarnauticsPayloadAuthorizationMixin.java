package local.cmi.mixin.warn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.core.WarnauticsNativeControls;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Revalidates ownership immediately before Warnautics' original server handlers write settings. */
@Pseudo
@Mixin(targets = "com.cbc_more_content.network.ModNetworking", remap = false)
public abstract class WarnauticsPayloadAuthorizationMixin {
    @WrapMethod(method = "lambda$handleLaunchpadSettings$0(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/LaunchpadSettingsPayload;)V", remap = false)
    private static void cmi$authorizeLaunchpadSettings(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedPayload(context, payload, "pos",
                "cbc_more_content:missile_launchpad")) original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleAim9Settings$18(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/Aim9SettingsPayload;)V", remap = false)
    private static void cmi$authorizeAim9Settings(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedPayload(context, payload, "pos", "cbc_more_content:aim9"))
            original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleRocketPodSettings$17(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/RocketPodSettingsPayload;)V", remap = false)
    private static void cmi$authorizeRocketPodSettings(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedPayload(context, payload, "pos", "cbc_more_content:rocket_pod"))
            original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleRadarSettings$16(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/RadarSettingsPayload;)V", remap = false)
    private static void cmi$authorizeRadarSettings(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedRadarSettingsPayload(context, payload))
            original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleHardpointMode$5(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/HardpointModePayload;)V", remap = false)
    private static void cmi$authorizeHardpointMode(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedPayload(context, payload, "pos", "cbc_more_content:hardpoint"))
            original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleConfigureC4$6(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/ConfigureC4Payload;)V", remap = false)
    private static void cmi$authorizeC4Settings(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedPayload(context, payload, "pos", "cbc_more_content:c4"))
            original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleC4Code$8(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/C4CodePayload;)V", remap = false)
    private static void cmi$authorizeC4Code(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedC4CodePayload(context, payload)) original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleSirenSettings$14(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/SirenSettingsPayload;)V", remap = false)
    private static void cmi$authorizeSirenSettings(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedPayload(context, payload, "pos", "cbc_more_content:siren"))
            original.call(context, payload);
    }

    @WrapMethod(method = "lambda$handleConfigureBomb$4(" +
            "Lnet/neoforged/neoforge/network/handling/IPayloadContext;" +
            "Lcom/cbc_more_content/network/ConfigureBombPayload;)V", remap = false)
    private static void cmi$authorizeBombSettings(IPayloadContext context, @Coerce Object payload,
            Operation<Void> original) {
        if (WarnauticsNativeControls.authorizedConfigureBombPayload(context, payload))
            original.call(context, payload);
    }
}
