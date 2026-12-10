package local.cmi.diplomacy;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/** Restricts only the two bytecode-verified PE AbstractArrow entity-impact families. */
public final class ProjectExplosiveImpactProtection {
    private static final Set<String> ENTITY_IMPACT_IDS = Set.of(
            "projectexplosive:fire_trail",
            "projectexplosive:nuclear_bomb");

    private ProjectExplosiveImpactProtection() {}

    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event == null || event.isCanceled() ||
                !(event.getRayTraceResult() instanceof EntityHitResult hit)) return;

        Projectile projectile = event.getProjectile();
        if (projectile == null || projectile.level().isClientSide()) return;
        String id = registryId(projectile);
        if (!targetsEntityImpact(id)) return;

        boolean allowed = WariumWorldMutationProtection.allowProjectExplosiveEntityEffectFrom(
                projectile, hit.getEntity());
        if (shouldCancelEntityImpact(id, true, allowed)) event.setCanceled(true);
    }

    private static String registryId(Projectile projectile) {
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType());
        return key == null ? null : key.toString();
    }

    static boolean targetsEntityImpact(String registryId) {
        return registryId != null && ENTITY_IMPACT_IDS.contains(registryId);
    }

    static boolean shouldCancelEntityImpact(String registryId, boolean entityHit, boolean effectAllowed) {
        return targetsEntityImpact(registryId) && entityHit && !effectAllowed;
    }
}
