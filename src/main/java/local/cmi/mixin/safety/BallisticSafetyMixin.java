package local.cmi.mixin.safety;

import com.happysg.radar.block.behavior.networks.WeaponFiringControl;
import com.llamalad7.mixinextras.sugar.Local;
import com.mrvew.firecontrol.ballistics.FiringSolver;
import com.mrvew.firecontrol.ballistics.TargetMotion;
import com.mrvew.firecontrol.ballistics.V3;
import com.mrvew.firecontrol.cannon.CannonProbe;
import com.mrvew.firecontrol.control.ComputerFireControl;
import com.mrvew.firecontrol.control.FireControlAccess;
import com.mrvew.firecontrol.block.BallisticComputerBlockEntity;
import com.mrvew.firecontrol.ship.Ships;
import local.cmi.core.BetterTargetingContactAdapter;
import local.cmi.core.CombatServices;
import local.cmi.core.SafetyAmmunition;
import local.cmi.core.TrajectorySafety;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Gates each native fire request and revalidates the selected target at the final call site. */
@Mixin(value = ComputerFireControl.class, remap = false)
public abstract class BallisticSafetyMixin {
    private static final String RUN = "run(Lcom/happysg/radar/block/behavior/networks/WeaponFiringControl;" +
            "Lcom/mrvew/firecontrol/control/FireControlAccess;" +
            "Lcom/mrvew/firecontrol/control/ComputerFireControl$State;" +
            "Lcom/mrvew/firecontrol/block/BallisticComputerBlockEntity;" +
            "Lnet/minecraft/server/level/ServerLevel;J)V";
    private static final String FIRE = "Lcom/mrvew/firecontrol/control/FireControlAccess;fc$fire(Z)V";

    // The pinned Better Targeting 1.0.0.1 method has six invocations at ordinals 0..5.
    // Earlier exits remain explicitly routed through the same deny/false behavior.
    @Redirect(method = RUN, at = @At(value = "INVOKE", target = FIRE, ordinal = 0, remap = false),
            require = 1, expect = 1, remap = false)
    private static void cmi$gate0(FireControlAccess access, boolean fire, WeaponFiringControl wfc,
            FireControlAccess original, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, long tick) {
        cmi$gate(access, fire, wfc, original, state, computer, level, null);
    }

    @Redirect(method = RUN, at = @At(value = "INVOKE", target = FIRE, ordinal = 1, remap = false),
            require = 1, expect = 1, remap = false)
    private static void cmi$gate1(FireControlAccess access, boolean fire, WeaponFiringControl wfc,
            FireControlAccess original, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, long tick) {
        cmi$gate(access, fire, wfc, original, state, computer, level, null);
    }

    @Redirect(method = RUN, at = @At(value = "INVOKE", target = FIRE, ordinal = 2, remap = false),
            require = 1, expect = 1, remap = false)
    private static void cmi$gate2(FireControlAccess access, boolean fire, WeaponFiringControl wfc,
            FireControlAccess original, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, long tick,
            @Local(index = 12) Object selected) {
        cmi$gate(access, fire, wfc, original, state, computer, level, selected);
    }

    @Redirect(method = RUN, at = @At(value = "INVOKE", target = FIRE, ordinal = 3, remap = false),
            require = 1, expect = 1, remap = false)
    private static void cmi$gate3(FireControlAccess access, boolean fire, WeaponFiringControl wfc,
            FireControlAccess original, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, long tick) {
        cmi$gate(access, fire, wfc, original, state, computer, level, null);
    }

    @Redirect(method = RUN, at = @At(value = "INVOKE", target = FIRE, ordinal = 4, remap = false),
            require = 1, expect = 1, remap = false)
    private static void cmi$gate4(FireControlAccess access, boolean fire, WeaponFiringControl wfc,
            FireControlAccess original, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, long tick) {
        cmi$gate(access, fire, wfc, original, state, computer, level, null);
    }

    /** Slot 12 is the Target returned by resolveTarget and remains live through bytecode offset 1669. */
    @Redirect(method = RUN, at = @At(value = "INVOKE", target = FIRE, ordinal = 5, remap = false),
            require = 1, expect = 1, remap = false)
    private static void cmi$gateFinal(FireControlAccess access, boolean fire, WeaponFiringControl wfc,
            FireControlAccess original, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, long tick,
            @Local(index = 12) Object selected) {
        cmi$gate(access, fire, wfc, original, state, computer, level, selected);
    }

    private static void cmi$gate(FireControlAccess access, boolean fire, WeaponFiringControl wfc,
            FireControlAccess original, ComputerFireControl.State state,
            BallisticComputerBlockEntity computer, ServerLevel level, Object selected) {
        if (access == null) return;
        if (!fire) { access.fc$fire(false); return; }
        if (original == null || access != original || wfc == null || computer == null || level == null ||
                wfc.cannonMount == null || selected == null) {
            access.fc$fire(false);
            return;
        }

        String key;
        try { key = ((ComputerTargetAccess) selected).cmi$key(); }
        catch (RuntimeException invalidTarget) { access.fc$fire(false); return; }
        var reference = BetterTargetingContactAdapter.identifyTargetKey(key);
        if (reference.isEmpty() || !BetterTargetingContactAdapter.authorizeResolvedTarget(
                wfc, original, state, computer, level, key)) {
            access.fc$fire(false);
            return;
        }

        var actor = CombatServices.actor(level, wfc.cannonMount.getBlockPos());
        var entity = wfc.cannonMount.getContraption();
        if (actor.owner() == null || entity == null) { access.fc$fire(false); return; }
        var load = CannonProbe.loadout(level, entity);
        var aim = CannonProbe.aim(level, entity);
        var shell = load.shell();
        // Unknown explosive clearance is refused rather than guessed.
        boolean kinetic = SafetyAmmunition.kinetic(entity);
        if (!kinetic || shell.muzzleSpeed() <= 0 ||
                !local.cmi.weapons.WeaponAdapters.validLifetime(shell.lifetimeTicks(), 1200)) {
            access.fc$fire(false);
            return;
        }
        var own = Ships.containing(level, wfc.cannonMount.getBlockPos());
        var vel = own == null ? V3.ZERO : Ships.v3(Ships.velocityAt(level, own, Ships.vec(aim.pivot())));
        // Preserve the existing path geometry and solver. Transit is scoped to this exact target.
        var solver = new FiringSolver(shell, aim.pivot(), vel, TargetMotion.fixed(aim.pivot()), 0, shell.lifetimeTicks());
        var path = solver.path(aim.barrel(), shell.lifetimeTicks()).stream().map(Ships::vec).toList();
        Entity exactTarget = reference.get().id().kind() == local.cmi.core.TargetId.Kind.ENTITY
                ? level.getEntity(reference.get().id().uuid()) : null;
        if (!TrajectorySafety.clearForAuthorizedTransit(level, actor, reference.get().id(),
                TrajectorySafety.TransitAction.COMBAT, path, 0.5, null, exactTarget)) {
            access.fc$fire(false);
            return;
        }
        // Revalidate after geometry and immediately before the exact FireAuthorization scope.
        if (!BetterTargetingContactAdapter.authorizeResolvedTarget(wfc, original, state, computer, level, key)) {
            access.fc$fire(false);
            return;
        }
        FireAuthorization.run(wfc, () -> access.fc$fire(true));
    }
}
