package local.cmi.diplomacy;

import java.util.List;
import local.cmi.core.NeutralizationPolicy;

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
        });
        check(WariumWorldMutationProtection.activeScopeDepth() == 0);
        check(WariumWorldMutationProtection.activeEffectContextDepth() == 0);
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

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError("Project Explosive effect protection assertion " + assertions +
                " failed: " + message);
    }

    private static void check(boolean condition) {
        check(condition, "deterministic production gate");
    }
}
