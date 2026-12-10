package local.cmi.diplomacy;

import java.util.List;
import net.minecraft.core.BlockPos;

/** Exercises production Air War effect filters, operation scopes, and fail-closed mutation flow. */
public final class AirWarEffectProtectionRegression {
    private static int assertions;

    private AirWarEffectProtectionRegression() {}

    public static void main(String[] args) {
        List<String> directSources = List.of(
                "create_the_air_wars:machinegun_shell", "create_the_air_wars:sc_250",
                "create_the_air_wars:rim_7", "create_the_air_wars:aim9x",
                "create_the_air_wars:nine_k_119m", "create_the_air_wars:c_25a",
                "create_the_air_wars:m_24", "create_the_air_wars:tomahawk",
                "create_the_air_wars:cannon_shell", "create_the_air_wars:fab_3000",
                "create_the_air_wars:vihr", "create_the_air_wars:fab_1500",
                "create_the_air_wars:kh101", "create_the_air_wars:x25ml",
                "create_the_air_wars:c75");
        for (String id : directSources) {
            check(AirWarEffectProtection.isDirectDamageSource(id), "exact direct-damage source: " + id);
            check(AirWarEffectProtection.shouldCancelDirectDamage(id, false),
                    "unauthorized exact direct damage is restricted: " + id);
            check(!AirWarEffectProtection.shouldCancelDirectDamage(id, true),
                    "authorized exact direct damage preserves native result: " + id);
        }
        for (String id : List.of("create_the_air_wars:auxiliary_projectile",
                "create_the_air_wars:heattrap_flare", "create_the_air_wars:fpv_drone",
                "create_the_air_wars:unknown", "minecraft:arrow")) {
            check(!AirWarEffectProtection.isDirectDamageSource(id),
                    "auxiliary or unknown entity is outside the direct-damage filter: " + id);
            check(!AirWarEffectProtection.shouldCancelDirectDamage(id, false),
                    "unlisted source does not acquire a new effect filter: " + id);
        }

        check(NativeExplosionProtection.recognizesSourceId("create_the_air_wars:fpv_drone"),
                "the bytecode-verified FPV drone explosion is recognized by exact ID");
        check(!NativeExplosionProtection.recognizesSourceId("create_the_air_wars:unknown"),
                "unknown Air War entities do not become explosion sources");
        check(NativeExplosionProtection.shouldProcessExplosion(true, true, true, null),
                "a null-source explosion is handled only inside the exact Air War utility scope");
        check(!NativeExplosionProtection.shouldProcessExplosion(true, true, false, null),
                "an unrelated null-source explosion remains untouched");
        check(NativeExplosionProtection.shouldProcessExplosion(true, true, false,
                "create_the_air_wars:fpv_drone"), "the exact FPV source remains covered without a wrapper");
        check(!NativeExplosionProtection.shouldProcessExplosion(false, true, true, null),
                "the explosion filter rejects calls outside the server thread");
        check(!AirWarEffectProtection.allowSableConstructionShockwave(),
                "the unapproved native Sable push remains blocked until its assigned integration cycle");

        int[] writes = {0};
        WariumWorldMutationProtection.runAirWarEffectOperation(null, null, () -> {
            check(WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 1,
                    "the Air War event marker is operation-scoped");
            check(WariumWorldMutationProtection.activeScopeDepth() == 1,
                    "world-mutation checks share the current Air War operation scope");
            check(WariumWorldMutationProtection.activeEffectContextDepth() == 1,
                    "entity effects receive a bounded current-operation context");
            check(!WariumWorldMutationProtection.allowEntityEffect(null),
                    "an absent target cannot receive an Air War effect");
            boolean result = WariumWorldMutationProtection.runWorldMutationResultIfAllowed(
                    null, BlockPos.ZERO, () -> {
                        writes[0]++;
                        return true;
                    }, false);
            check(!result && writes[0] == 0,
                    "an unresolvable territory blocks the actual mutation callback");

            WariumWorldMutationProtection.runAirWarEffectOperation(null, null, () ->
                    check(WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 2,
                            "nested Air War operations retain an isolated top context"));
            check(WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 1,
                    "nested scope returns to its parent before the operation completes");
        });
        check(WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 0 &&
                        WariumWorldMutationProtection.activeScopeDepth() == 0 &&
                        WariumWorldMutationProtection.activeEffectContextDepth() == 0,
                "all Air War contexts are removed after normal completion");

        boolean exceptionPropagated = false;
        try {
            WariumWorldMutationProtection.runAirWarEffectOperation(null, null, () -> {
                throw new IllegalStateException("Air War effect cleanup");
            });
        } catch (IllegalStateException expected) {
            exceptionPropagated = true;
        }
        check(exceptionPropagated && WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 0 &&
                        WariumWorldMutationProtection.activeScopeDepth() == 0 &&
                        WariumWorldMutationProtection.activeEffectContextDepth() == 0,
                "operation, entity, and explosion contexts are removed after an exception");

        check(!WariumWorldMutationProtection.allowsEntityEffect(true, false, false,
                true, false, false, false), "unknown-source player effects remain blocked");
        check(!WariumWorldMutationProtection.allowsEntityEffect(true, false, false,
                false, false, false, true), "unknown-source effects remain blocked in protected territory");
        check(WariumWorldMutationProtection.allowsEntityEffect(true, false, false,
                false, false, false, false), "ordinary non-player effects in unprotected land retain native behavior");
        check(WariumWorldMutationProtection.entityEffectCheckAvailable(255, 256),
                "the last configured per-operation entity check is available");
        check(!WariumWorldMutationProtection.entityEffectCheckAvailable(256, 256),
                "entity-effect work stops at the existing operation budget");

        System.out.println("AirWarEffectProtectionRegression: " + assertions + " assertions passed");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError("Air War effect protection assertion " + assertions +
                " failed: " + message);
    }
}
