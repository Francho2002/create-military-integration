package local.cmi.diplomacy;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Restrictive filters for exact Air War damage sources; this class grants no targeting or neutralization rights. */
public final class AirWarEffectProtection {
    private static final Set<String> DIRECT_DAMAGE_SOURCE_IDS = Set.of(
            "create_the_air_wars:machinegun_shell",
            "create_the_air_wars:sc_250",
            "create_the_air_wars:rim_7",
            "create_the_air_wars:aim9x",
            "create_the_air_wars:nine_k_119m",
            "create_the_air_wars:c_25a",
            "create_the_air_wars:m_24",
            "create_the_air_wars:tomahawk",
            "create_the_air_wars:cannon_shell",
            "create_the_air_wars:fab_3000",
            "create_the_air_wars:vihr",
            "create_the_air_wars:fab_1500",
            "create_the_air_wars:kh101",
            "create_the_air_wars:x25ml",
            "create_the_air_wars:c75");

    private AirWarEffectProtection() {}

    /** Uses NeoForge's cancellable pre-damage event only for exact registered Air War weapon entities. */
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event == null || event.isCanceled() ||
                !(event.getEntity().level() instanceof ServerLevel level) || level.getServer() == null ||
                !level.getServer().isSameThread()) return;

        Entity source = event.getSource().getDirectEntity();
        String id = registryId(source);
        if (!isDirectDamageSource(id)) return;

        boolean allowed = WariumWorldMutationProtection.allowAirWarEntityEffect(
                level, source, event.getEntity());
        if (shouldCancelDirectDamage(id, allowed)) event.setCanceled(true);
    }

    private static String registryId(Entity entity) {
        if (entity == null) return null;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key == null ? null : key.toString();
    }

    static boolean isDirectDamageSource(String registryId) {
        return registryId != null && DIRECT_DAMAGE_SOURCE_IDS.contains(registryId);
    }

    static boolean shouldCancelDirectDamage(String registryId, boolean effectAllowed) {
        return isDirectDamageSource(registryId) && !effectAllowed;
    }

    /** Air War's audited pushConstructions helper enumerates Sable sublevels; Cycle 09 owns that actuation. */
    public static boolean allowSableConstructionShockwave() {
        return false;
    }
}
