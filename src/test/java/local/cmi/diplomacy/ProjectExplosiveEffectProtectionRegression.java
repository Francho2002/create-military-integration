package local.cmi.diplomacy;

import java.util.List;
import local.cmi.core.NeutralizationPolicy;
import net.minecraft.core.BlockPos;

/** Deterministic checks of the production gates used by the localized Project: Explosive mixins. */
public final class ProjectExplosiveEffectProtectionRegression {
    private static int assertions;

    private ProjectExplosiveEffectProtectionRegression() {}

    public static void main(String[] args) {
        List<String> nativeExplosionSources = List.of(
                "projectexplosive:small_bomb", "projectexplosive:big_bomb",
                "projectexplosive:icbm", "projectexplosive:icbm_booster");
        for (String id : nativeExplosionSources) {
            check(NativeExplosionProtection.recognizesSourceId(id), "exact native explosion source " + id);
            check(NativeExplosionProtection.shouldProcessExplosion(true, true, false, id),
                    "server-side event gate recognizes " + id);
        }
        for (String id : List.of("projectexplosive:fire_bomb", "projectexplosive:nuclear_bomb",
                "projectexplosive:smoketrail", "projectexplosive:fire_trail", "projectexplosive:multi_block",
                "projectexplosive:unknown", "minecraft:tnt", "minecraft:creeper")) {
            check(!NativeExplosionProtection.recognizesSourceId(id), "unverified event source stays excluded " + id);
            check(!NativeExplosionProtection.shouldProcessExplosion(true, true, false, id),
                    "no native event integration inferred for " + id);
        }
        check(!NativeExplosionProtection.shouldProcessExplosion(false, true, false,
                "projectexplosive:small_bomb"));
        check(!NativeExplosionProtection.shouldProcessExplosion(true, false, false,
                "projectexplosive:small_bomb"));
        check(!NativeExplosionProtection.shouldProcessExplosion(true, true, false, null));
        check(!NativeExplosionProtection.shouldProcessExplosion(true, true, false, "projectexplosive:"));

        var unclaimed = FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.UNCLAIMED);
        var claimed = FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN);
        check(WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true,
                false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(claimed, true, true, true,
                false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, false, true, true,
                false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, false,
                false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true,
                true, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true,
                false, true, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true,
                false, false, false));

        check(!WariumWorldMutationProtection.allowsEntityEffect(true, false, false,
                true, false, false, false));
        check(!WariumWorldMutationProtection.allowsEntityEffect(true, true, false,
                false, true, false, true));
        check(WariumWorldMutationProtection.allowsEntityEffect(true, true, false,
                false, true, true, true));
        check(WariumWorldMutationProtection.allowsEntityEffect(false, false, false,
                true, false, false, false));
        check(WariumWorldMutationProtection.entityEffectCheckAvailable(255, 256),
                "the final available target effect check remains usable");
        check(!WariumWorldMutationProtection.entityEffectCheckAvailable(256, 256),
                "the PE effect scope rejects work after its 256-target budget");

        check(ProjectExplosiveImpactProtection.targetsEntityImpact("projectexplosive:fire_trail"));
        check(ProjectExplosiveImpactProtection.targetsEntityImpact("projectexplosive:nuclear_bomb"));
        for (String id : List.of("projectexplosive:small_bomb", "projectexplosive:big_bomb",
                "projectexplosive:smoketrail", "projectexplosive:icbm", "minecraft:arrow")) {
            check(!ProjectExplosiveImpactProtection.targetsEntityImpact(id),
                    "entity impact guard remains limited to audited AbstractArrow families " + id);
            check(!ProjectExplosiveImpactProtection.shouldCancelEntityImpact(id, true, false));
        }
        check(!ProjectExplosiveImpactProtection.shouldCancelEntityImpact(
                "projectexplosive:fire_trail", false, false), "block impacts retain their native route");
        check(!ProjectExplosiveImpactProtection.shouldCancelEntityImpact(
                "projectexplosive:nuclear_bomb", true, true), "authorized entity impact is preserved");
        check(ProjectExplosiveImpactProtection.shouldCancelEntityImpact(
                "projectexplosive:nuclear_bomb", true, false), "unauthorized entity impact is canceled");

        check(!WariumWorldMutationProtection.effectContextAllowed(true, false, false),
                "PE entity effects fail closed without context");
        check(!WariumWorldMutationProtection.effectContextAllowed(true, true, false),
                "a Warium-only context cannot authorize PE effects");
        check(WariumWorldMutationProtection.effectContextAllowed(true, true, true),
                "an explicit PE context authorizes policy evaluation");
        check(WariumWorldMutationProtection.effectContextAllowed(false, false, false),
                "unscoped shared Warium behavior remains unchanged");

        check(WariumWorldMutationProtection.hasEligibleFallingPosition(true, true, true, true, true));
        check(!WariumWorldMutationProtection.hasEligibleFallingPosition(true, true, false, true, true));
        check(!WariumWorldMutationProtection.hasEligibleFallingPosition(true, true, true, false, true));
        check(!WariumWorldMutationProtection.hasEligibleFallingPosition(true, true, true, true, false));
        check(!WariumWorldMutationProtection.hasEligibleFallingPosition(false, true, true, true, true));

        int[] mutationEffects = {0};
        check(WariumWorldMutationProtection.runAuthorizedMutationResult(false, () -> {
            mutationEffects[0]++;
            return "modified";
        }, "denied").equals("denied"));
        check(mutationEffects[0] == 0, "denial skips original mutation and debris side effects");
        check(WariumWorldMutationProtection.runAuthorizedMutationResult(true, () -> {
            mutationEffects[0]++;
            return "native-result";
        }, "denied").equals("native-result"));
        check(mutationEffects[0] == 1, "allowed result and original operation are preserved");
        check(WariumWorldMutationProtection.runWorldMutationResultIfAllowed(null, BlockPos.ZERO, () -> {
            mutationEffects[0]++;
            return "modified";
        }, null) == null);
        check(mutationEffects[0] == 1, "production world gate rejects unknown level before conversion");
        fallingBlockConversionLifecycle();

        for (String id : List.of("projectexplosive:small_bomb", "projectexplosive:big_bomb",
                "projectexplosive:fire_bomb", "projectexplosive:nuclear_bomb", "projectexplosive:icbm",
                "projectexplosive:icbm_booster", "projectexplosive:smoketrail", "projectexplosive:fire_trail",
                "projectexplosive:multi_block")) {
            check(!NeutralizationPolicy.allows(id, true), "effect protection does not expand neutralization " + id);
        }

        WariumWorldMutationProtection.runBoundedEntityEffectOperation(null, null, () -> {
            check(WariumWorldMutationProtection.activeScopeDepth() == 1);
            check(WariumWorldMutationProtection.activeEffectContextDepth() == 1);
            check(WariumWorldMutationProtection.activeEffectAuthor() == null);
            check(!WariumWorldMutationProtection.activeEffectContextIsProjectExplosive());
        });
        check(WariumWorldMutationProtection.activeScopeDepth() == 0);
        check(WariumWorldMutationProtection.activeEffectContextDepth() == 0);
        WariumWorldMutationProtection.runBoundedProjectExplosiveEffectOperation(null, null, () -> {
            check(WariumWorldMutationProtection.activeScopeDepth() == 1);
            check(WariumWorldMutationProtection.activeEffectContextDepth() == 1);
            check(WariumWorldMutationProtection.activeEffectContextIsProjectExplosive());
            WariumWorldMutationProtection.runBoundedEntityEffectOperation(null, null, () -> {
                check(!WariumWorldMutationProtection.activeEffectContextIsProjectExplosive(),
                        "nested Warium work cannot inherit the PE-specific context");
            });
            check(WariumWorldMutationProtection.activeEffectContextIsProjectExplosive(),
                    "the PE-specific context is restored after a nested operation");
        });
        check(WariumWorldMutationProtection.activeScopeDepth() == 0);
        check(WariumWorldMutationProtection.activeEffectContextDepth() == 0);
        try {
            WariumWorldMutationProtection.runBoundedProjectExplosiveEffectOperation(null, null, () -> {
                throw new IllegalStateException("PE-only context cleanup");
            });
        } catch (IllegalStateException expected) {
            check(WariumWorldMutationProtection.activeScopeDepth() == 0);
            check(WariumWorldMutationProtection.activeEffectContextDepth() == 0);
        }
        try {
            WariumWorldMutationProtection.runBoundedEntityEffectOperation(null, null, () -> {
                throw new IllegalStateException("PE effect context cleanup");
            });
        } catch (IllegalStateException expected) {
            check(WariumWorldMutationProtection.activeScopeDepth() == 0);
            check(WariumWorldMutationProtection.activeEffectContextDepth() == 0);
        }
        check(WariumWorldMutationProtection.runOperationResult(null, () -> 17) == 17);
        check(WariumWorldMutationProtection.activeScopeDepth() == 0);
        boolean resultScopeFailurePropagated = false;
        try {
            WariumWorldMutationProtection.runOperationResult(null, () -> {
                throw new IllegalStateException("PE mutation scope cleanup");
            });
        } catch (IllegalStateException expected) {
            resultScopeFailurePropagated = true;
            check(WariumWorldMutationProtection.activeScopeDepth() == 0,
                    "result-preserving mutation scope cleans up after failure");
        }
        check(resultScopeFailurePropagated, "result-preserving mutation scope propagates operation failures");

        System.out.println("Project Explosive effect protection regression passed: " + assertions +
                " deterministic assertions");
    }

    private static void fallingBlockConversionLifecycle() {
        check(WariumWorldMutationProtection.budgetAvailable(0, 0, false),
                "a fresh operation has mutation budget");
        check(WariumWorldMutationProtection.budgetAvailable(
                WariumWorldMutationProtection.MAX_MUTATIONS - 1, 0, false),
                "the final existing mutation check is available");
        check(!WariumWorldMutationProtection.budgetAvailable(
                WariumWorldMutationProtection.MAX_MUTATIONS, 0, false),
                "the mutation budget remains capped at its configured maximum");

        Object world = new Object();
        BlockPos source = new BlockPos(12, 80, -4);
        int[] authorizationCalls = {0};
        int[] setBlockCalls = {0};
        int[] debrisCalls = {0};
        int[] usedBudget = {WariumWorldMutationProtection.MAX_MUTATIONS - 1};
        Object allowedResult = WariumWorldMutationProtection.runFallingBlockConversionContext(world, source, () -> {
            WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(world, source, () -> {
                authorizationCalls[0]++;
                boolean allowed = WariumWorldMutationProtection.budgetAvailable(usedBudget[0], 0, false);
                if (allowed) usedBudget[0]++;
                return allowed;
            }, () -> {
                setBlockCalls[0]++;
                return true;
            });
            return WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> {
                debrisCalls[0]++;
                return "native-debris";
            }, null);
        });
        check("native-debris".equals(allowedResult), "successful source removal preserves native debris result");
        check(authorizationCalls[0] == 1, "the final budget slot is checked exactly once at setBlock");
        check(setBlockCalls[0] == 1 && debrisCalls[0] == 1,
                "successful original removal permits the original fall call exactly once");
        check(usedBudget[0] == WariumWorldMutationProtection.MAX_MUTATIONS,
                "the flow consumes one existing budget entry without increasing its limit");
        check(WariumWorldMutationProtection.activeFallingBlockContextDepth() == 0,
                "the source-removal result expires with its conversion operation");
        check(WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> "stale", null) == null,
                "a completed operation cannot reuse its source-removal result");

        int[] externalRejectedDebris = {0};
        Object externalRejected = WariumWorldMutationProtection.runFallingBlockConversionContext(world, source,
                () -> {
                    boolean removed = WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(world, source,
                            () -> true, () -> false);
                    check(!removed, "a native setBlock rejection from another handler is recorded");
                    return WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> {
                        externalRejectedDebris[0]++;
                        return "must-not-fall";
                    }, null);
                });
        check(externalRejected == null && externalRejectedDebris[0] == 0,
                "a foreign setBlock rejection prevents all later debris effects");

        int[] deniedWriteCalls = {0};
        int[] deniedFallCalls = {0};
        Object budgetDenied = WariumWorldMutationProtection.runFallingBlockConversionContext(world, source, () -> {
            WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(world, source,
                    () -> WariumWorldMutationProtection.budgetAvailable(
                            WariumWorldMutationProtection.MAX_MUTATIONS, 0, false),
                    () -> {
                        deniedWriteCalls[0]++;
                        return true;
                    });
            return WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> {
                deniedFallCalls[0]++;
                return "must-not-fall";
            }, null);
        });
        check(budgetDenied == null && deniedWriteCalls[0] == 0 && deniedFallCalls[0] == 0,
                "an exhausted budget blocks source removal and debris");

        Object mismatched = WariumWorldMutationProtection.runFallingBlockConversionContext(world, source, () -> {
            boolean otherWorldWrite = WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(
                    new Object(), source, () -> true, () -> true);
            boolean otherPositionWrite = WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(
                    world, source.above(), () -> true, () -> true);
            Object wrongFall = WariumWorldMutationProtection.runFallingBlockFall(
                    world, source.above(), () -> "must-not-fall", null);
            check(!otherWorldWrite && !otherPositionWrite && wrongFall == null,
                    "world and exact physical source position must match the active conversion");
            return WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> "no-source", null);
        });
        check(mismatched == null, "mismatched calls cannot acquire conversion authority");

        Object nested = WariumWorldMutationProtection.runFallingBlockConversionContext(world, source, () -> {
            check(WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(
                    world, source, () -> true, () -> true), "outer conversion records its own source removal");
            Object inner = WariumWorldMutationProtection.runFallingBlockConversionContext(new Object(), source,
                    () -> WariumWorldMutationProtection.runFallingBlockFall(
                            world, source, () -> "cross-scope", null));
            check(inner == null, "nested PE work cannot consume an outer conversion result");
            return WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> "outer-debris", null);
        });
        check("outer-debris".equals(nested), "outer conversion resumes after nested work completes");
        check(WariumWorldMutationProtection.activeFallingBlockContextDepth() == 0,
                "nested conversion scopes are fully removed");

        int[] wariumNestedDebrisCalls = {0};
        WariumWorldMutationProtection.runBoundedEntityEffectOperation(null, null, () -> {
            check(WariumWorldMutationProtection.activeScopeDepth() == 1 &&
                    WariumWorldMutationProtection.activeEffectContextDepth() == 1,
                    "an existing Warium operation retains its own scopes");
            Object scopedResult = WariumWorldMutationProtection.runFallingBlockConversionContext(
                    world, source, () -> {
                        check(WariumWorldMutationProtection.activeScopeDepth() == 1 &&
                                WariumWorldMutationProtection.activeFallingBlockContextDepth() == 1,
                                "the PE conversion context does not replace the active Warium operation");
                        check(WariumWorldMutationProtection.activeEffectAuthor() == null &&
                                !WariumWorldMutationProtection.activeEffectContextIsProjectExplosive(),
                                "conversion provenance does not create or inherit an effect author");
                        WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(
                                world, source, () -> true, () -> true);
                        return WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> {
                            wariumNestedDebrisCalls[0]++;
                            return "nested-native-debris";
                        }, null);
                    });
            check("nested-native-debris".equals(scopedResult),
                    "the nested source result remains bound to the PE conversion only");
            check(WariumWorldMutationProtection.activeScopeDepth() == 1 &&
                    WariumWorldMutationProtection.activeEffectContextDepth() == 1,
                    "the enclosing Warium scope is restored after PE conversion");
        });
        check(wariumNestedDebrisCalls[0] == 1 && WariumWorldMutationProtection.activeScopeDepth() == 0 &&
                WariumWorldMutationProtection.activeEffectContextDepth() == 0,
                "nested Warium and PE contexts clean up independently");

        int[] unscopedMutationCalls = {0};
        int[] unscopedFallCalls = {0};
        check(!WariumWorldMutationProtection.attemptFallingBlockSourceRemoval(world, source, () -> {
            unscopedMutationCalls[0]++;
            return true;
        }, () -> {
            unscopedMutationCalls[0]++;
            return true;
        }), "missing conversion context rejects before setBlock");
        check(WariumWorldMutationProtection.runFallingBlockFall(world, source, () -> {
            unscopedFallCalls[0]++;
            return "must-not-fall";
        }, null) == null && unscopedMutationCalls[0] == 0 && unscopedFallCalls[0] == 0,
                "unscoped PE calls neither mutate nor create debris");

        boolean exceptionPropagated = false;
        try {
            WariumWorldMutationProtection.runFallingBlockConversionContext(world, source, () -> {
                throw new IllegalStateException("falling conversion cleanup");
            });
        } catch (IllegalStateException expected) {
            exceptionPropagated = true;
        }
        check(exceptionPropagated && WariumWorldMutationProtection.activeFallingBlockContextDepth() == 0,
                "conversion context is cleaned up when the original helper throws");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError("Project Explosive effect protection assertion " + assertions +
                " failed: " + message);
    }

    private static void check(boolean condition) {
        check(condition, "deterministic production gate");
    }
}
