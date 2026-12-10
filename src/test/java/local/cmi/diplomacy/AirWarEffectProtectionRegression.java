package local.cmi.diplomacy;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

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
                    "the Air War entity-protection context is operation-scoped");
            check(WariumWorldMutationProtection.activeAirWarExplosionContextDepth() == 0,
                    "the entity-protection operation does not open an explosion-identification context");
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
                            "nested Air War operations retain a nested entity context"));
            check(WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 1,
                    "nested scope returns to its parent before the operation completes");
        });
        check(WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 0 &&
                        WariumWorldMutationProtection.activeAirWarExplosionContextDepth() == 0 &&
                        WariumWorldMutationProtection.activeScopeDepth() == 0 &&
                        WariumWorldMutationProtection.activeEffectContextDepth() == 0,
                "all Air War contexts are removed after normal completion");

        boolean exceptionPropagated = false;
        try {
            WariumWorldMutationProtection.runAirWarEffectOperation(null, null, () -> {
                WariumWorldMutationProtection.runAirWarExplosionCallContext(new Object(), null,
                        0, 0, 0, 1.0f, () -> {
                            WariumWorldMutationProtection.runAirWarDamageCallback(() -> {
                                throw new IllegalStateException("Air War effect cleanup");
                            });
                        });
            });
        } catch (IllegalStateException expected) {
            exceptionPropagated = true;
        }
        check(exceptionPropagated && WariumWorldMutationProtection.activeAirWarEffectContextDepth() == 0 &&
                        WariumWorldMutationProtection.activeAirWarExplosionContextDepth() == 0 &&
                        WariumWorldMutationProtection.activeAirWarDamageContextDepth() == 0 &&
                        WariumWorldMutationProtection.activeScopeDepth() == 0 &&
                        WariumWorldMutationProtection.activeEffectContextDepth() == 0,
                "mutation, entity, and exact-explosion contexts are removed after an exception");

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

        check(WariumWorldMutationProtection.effectContextAllowed(false, false, false),
                "unscoped Warium entity-effect semantics remain unchanged");
        check(!WariumWorldMutationProtection.effectContextAllowed(true, false, false),
                "Project Explosive's unscoped fail-closed policy remains unchanged");

        Object levelIdentity = new Object();
        Vec3 center = new Vec3(10.0, 20.0, 30.0);
        WariumWorldMutationProtection.runAirWarExplosionCallContext(levelIdentity, null,
                10.0, 20.0, 30.0, 4.0f, () -> {
                    boolean exactExplosion = WariumWorldMutationProtection.isCurrentAirWarExplosionCall(
                            levelIdentity, null, center, 4.0f);
                    check(exactExplosion,
                            "null-source explosion matches only the exact level, center, and radius call");
                    check(NativeExplosionProtection.shouldProcessExplosion(true, true, exactExplosion, null),
                            "the production event policy accepts a null-source explosion only for its exact call");
                    check(!WariumWorldMutationProtection.isCurrentAirWarExplosionCall(
                                    levelIdentity, null, center, 4.1f),
                            "an unrelated null-source explosion with a different radius is not classified");
                    check(!NativeExplosionProtection.shouldProcessExplosion(true, true,
                                    WariumWorldMutationProtection.isCurrentAirWarExplosionCall(
                                            levelIdentity, null, center, 4.1f), null),
                            "an unrelated null-source event is excluded by the production event policy");
                    check(!WariumWorldMutationProtection.isCurrentAirWarExplosionCall(
                                    new Object(), null, center, 4.0f),
                            "an unrelated null-source explosion in another level is not classified");
                    WariumWorldMutationProtection.runAirWarExplosionCallContext(levelIdentity, null,
                            10.0, 20.0, 30.0, 6.0f, () -> {
                                check(WariumWorldMutationProtection.isCurrentAirWarExplosionCall(
                                                levelIdentity, null, center, 6.0f),
                                        "a nested exact explosion receives its own call marker");
                                check(!WariumWorldMutationProtection.isCurrentAirWarExplosionCall(
                                                levelIdentity, null, center, 4.0f),
                                        "a nested explosion cannot borrow its parent's marker");
                            });
                    check(WariumWorldMutationProtection.isCurrentAirWarExplosionCall(
                                    levelIdentity, null, center, 4.0f),
                            "the parent explosion marker is restored after nested dispatch");
                });
        check(WariumWorldMutationProtection.activeAirWarExplosionContextDepth() == 0,
                "exact-call explosion marker is removed on completion");

        Object outerExplosion = new Object();
        Object unrelatedExplosion = new Object();
        WariumWorldMutationProtection.runAirWarExplosionInstanceContext(outerExplosion, () -> {
            check(WariumWorldMutationProtection.isCurrentAirWarExplosionInstance(outerExplosion),
                    "the projectile-impact path matches its exact Explosion instance");
            check(!WariumWorldMutationProtection.isCurrentAirWarExplosionInstance(unrelatedExplosion),
                    "a nested unrelated explosion object does not match the projectile-impact marker");
        });

        WariumWorldMutationProtection.runAirWarEffectOperation(null, null, () -> {
            check(WariumWorldMutationProtection.activeAirWarExplosionContextDepth() == 0,
                    "entity and mutation scopes do not implicitly identify explosions");
            check(WariumWorldMutationProtection.isCurrentAirWarEntityEffectContext(null, null),
                    "the Air War entity-effect context is independently active");
            check(!WariumWorldMutationProtection.isCurrentAirWarExplosionCall(null, null, center, 4.0f),
                    "a damage operation cannot be mistaken for an explosion call");
            check(WariumWorldMutationProtection.activeAirWarEntityEffectChecks() == 0 &&
                            WariumWorldMutationProtection.activeAirWarEntityEffectMaximum() == 256,
                    "the operation starts with the existing bounded entity-effect budget");
            for (int i = 0; i < 255; i++)
                check(WariumWorldMutationProtection.reserveActiveAirWarEntityEffectCheck(),
                        "reserved entity-effect check remains within the shared budget");
            WariumWorldMutationProtection.runAirWarEntityEffectOperation(null, null, () -> {
                check(WariumWorldMutationProtection.activeAirWarEntityEffectChecks() == 255,
                        "nested Air War effects reuse the current operation budget");
                check(WariumWorldMutationProtection.reserveActiveAirWarEntityEffectCheck(),
                        "the final shared entity-effect check remains available");
                check(!WariumWorldMutationProtection.reserveActiveAirWarEntityEffectCheck(),
                        "nested effects fail closed when the shared budget is exhausted");
            });
            check(WariumWorldMutationProtection.activeAirWarEntityEffectChecks() == 256,
                    "the parent observes nested reservations without a budget reset");
        });

        check(!WariumWorldMutationProtection.isCurrentAirWarEntityEffectContext(null, null),
                "an Air War damage check cannot inherit an absent operation context");
        check(!WariumWorldMutationProtection.allowAirWarEntityEffect(null, null, null),
                "the Air War-specific path fails closed when identity and target are absent");

        check(!WariumWorldMutationProtection.airWarDamageApplied(),
                "there is no accepted damage result outside the exact callback");
        int[] dependentEffects = {0};
        WariumWorldMutationProtection.runAirWarDamageCallback(() -> {
            check(WariumWorldMutationProtection.activeAirWarDamageContextDepth() == 1 &&
                            !WariumWorldMutationProtection.airWarDamageApplied(),
                    "the dependent-effect guard starts closed for each callback");
            WariumWorldMutationProtection.recordAirWarDamageResult(false);
            check(!WariumWorldMutationProtection.airWarDamageApplied(),
                    "a rejected hurt result blocks dependent movement and synchronization");
            WariumWorldMutationProtection.runAirWarSecondaryEffectIfDamageApplied(
                    () -> dependentEffects[0]++);
            check(dependentEffects[0] == 0,
                    "a rejected native hurt skips the production gate for dependent effects");
            WariumWorldMutationProtection.runAirWarDamageCallback(() -> {
                WariumWorldMutationProtection.recordAirWarDamageResult(true);
                check(WariumWorldMutationProtection.airWarDamageApplied(),
                        "an accepted nested hurt enables only its own dependent effects");
            });
            check(!WariumWorldMutationProtection.airWarDamageApplied(),
                    "nested callback results do not leak into their parent");
            WariumWorldMutationProtection.recordAirWarDamageResult(true);
            check(WariumWorldMutationProtection.airWarDamageApplied(),
                    "an accepted native hurt preserves the original secondary effect path");
            WariumWorldMutationProtection.runAirWarSecondaryEffectIfDamageApplied(
                    () -> dependentEffects[0]++);
            check(dependentEffects[0] == 1,
                    "an accepted native hurt runs the production gate for dependent effects");
        });
        WariumWorldMutationProtection.runAirWarSecondaryEffectIfDamageApplied(
                () -> dependentEffects[0]++);
        check(!WariumWorldMutationProtection.airWarDamageApplied() &&
                        WariumWorldMutationProtection.activeAirWarDamageContextDepth() == 0 &&
                        dependentEffects[0] == 1,
                "damage-result authority and dependent effects are removed when the callback completes");

        System.out.println("AirWarEffectProtectionRegression: " + assertions + " assertions passed");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError("Air War effect protection assertion " + assertions +
                " failed: " + message);
    }
}
