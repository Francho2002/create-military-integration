package local.cmi.mixin.safety;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Gives only the audited PE effect entities a bounded, per-tick protection context. */
@Pseudo
@Mixin(targets = {
        "lil1llilol11.lo1i1iloioil.l0io0i1o00lll00olo0110ii", // small_bomb
        "lil1llilol11.lo1i1iloioil.llooi0ilol1o11oiliioo1ll", // big_bomb
        "lil1llilol11.lo1i1iloioil.l0l1o0io1lol11iioiooii0i", // fire_bomb
        "lil1llilol11.lo1i1iloioil.l0ii1100ol1i0i00oiiliioo", // nuclear_bomb
        "lil1llilol11.lo1i1iloioil.l11l1oi10liliioloilo0o10", // icbm
        "lil1llilol11.lo1i1iloioil.llooooioio010iooii10loi0", // icbm_booster
        "lil1llilol11.lo1i1iloioil.lo1iioil1oo1i0io01l1i1lo", // smoketrail
        "lil1llilol11.lo1i1iloioil.l0oiil00li01l1i11110ii01"  // multi_block
}, remap = false)
public abstract class ProjectExplosiveEffectScopeMixin {
    @WrapMethod(method = "tick()V", remap = false)
    private void cmi$scopeNativeEffects(Operation<Void> original) {
        Entity source = (Entity) (Object) this;
        Level level = source.level();
        WariumWorldMutationProtection.runBoundedProjectExplosiveEffectOperation(level, new Entity[] {source},
                () -> original.call());
    }
}
