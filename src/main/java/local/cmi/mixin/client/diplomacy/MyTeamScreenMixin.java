package local.cmi.mixin.client.diplomacy;

import dev.ftb.mods.ftblibrary.ui.Button;
import dev.ftb.mods.ftbteams.client.gui.MyTeamScreen;
import local.cmi.client.diplomacy.FtbDiplomacyClient;
import local.cmi.client.diplomacy.DiplomacyScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds one localized button in free space of FTB's own top toolbar, leaving its screen and controls intact. */
@Mixin(MyTeamScreen.class)
public abstract class MyTeamScreenMixin {
    @Unique private Button cmi$diplomacyButton;

    @Inject(method = "addWidgets", at = @At("TAIL"))
    private void cmi$addDiplomacyButton(CallbackInfo ci) {
        MyTeamScreen screen = (MyTeamScreen) (Object) this;
        cmi$diplomacyButton = new Button.Builder(screen, mouse -> {
            var teamId = FtbDiplomacyClient.currentTeamId();
            if (teamId == null) return;
            DiplomacyScreen diplomacy = new DiplomacyScreen(teamId);
            diplomacy.setPreviousScreen(Minecraft.getInstance().screen);
            diplomacy.openGui();
        }).withLabel(Component.translatable("cmi.diplomacy.button")).build();
        screen.add(cmi$diplomacyButton);
    }

    @Inject(method = "alignWidgets", at = @At("TAIL"))
    private void cmi$alignDiplomacyButton(CallbackInfo ci) {
        if (cmi$diplomacyButton == null) return;
        MyTeamScreen screen = (MyTeamScreen) (Object) this;
        int freeWidth = Math.max(0, screen.width - 149);
        int buttonWidth = Math.min(88, freeWidth);
        int x = 76 + Math.max(0, (freeWidth - buttonWidth) / 2);
        cmi$diplomacyButton.setPosAndSize(x, 3, buttonWidth, 16);
    }
}
