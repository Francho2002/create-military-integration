package local.cmi.mixin.safety;

import com.mrvew.firecontrol.block.BallisticComputerBlockEntity;
import com.mrvew.firecontrol.control.ComputerFireControl;
import com.mrvew.firecontrol.control.FireControlAccess;
import com.mrvew.firecontrol.target.Contact;
import com.happysg.radar.block.behavior.networks.WeaponFiringControl;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.List;
import local.cmi.core.BetterTargetingContactAdapter;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Narrows native fire-control contacts before the original AutoTargeting picker sees them. */
@Mixin(value = ComputerFireControl.class, remap = false)
public abstract class BetterTargetingSelectionMixin {
    /**
     * The pinned BT 1.0.0.1 resolveTarget bytecode has three allContacts() call sites
     * (gunner, designated-contact lookup, and the AUTO selector). All share this adapter.
     */
    @Redirect(method = "resolveTarget(Lcom/happysg/radar/block/behavior/networks/WeaponFiringControl;Lcom/mrvew/firecontrol/control/FireControlAccess;Lcom/mrvew/firecontrol/control/ComputerFireControl$State;Lcom/mrvew/firecontrol/block/BallisticComputerBlockEntity;Lnet/minecraft/server/level/ServerLevel;Ldev/ryanhcode/sable/companion/SubLevelAccess;JLjava/lang/String;Ljava/lang/String;)Lcom/mrvew/firecontrol/control/ComputerFireControl$Target;", at = @At(value = "INVOKE",
            target = "Lcom/mrvew/firecontrol/block/BallisticComputerBlockEntity;allContacts()Ljava/util/List;"),
            require = 3, expect = 3, remap = false)
    private static List<Contact> cmi$filterAuthorizedContacts(BallisticComputerBlockEntity contactComputer,
            WeaponFiringControl wfc, FireControlAccess access, ComputerFireControl.State state,
            BallisticComputerBlockEntity selectedComputer, ServerLevel level, SubLevelAccess ownShip,
            long now, String battery, String gun) {
        List<Contact> original = contactComputer.allContacts();
        return BetterTargetingContactAdapter.contactsForSelection(contactComputer, original,
                wfc, access, state, selectedComputer, level);
    }
}
