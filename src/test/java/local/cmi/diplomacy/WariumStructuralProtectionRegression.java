package local.cmi.diplomacy;

import java.util.UUID;
import local.cmi.core.CombatServices;
import local.cmi.core.Relation;

/** Deterministic regression of production territorial gates used by structural damage routes. */
public final class WariumStructuralProtectionRegression {
    private static int assertions;
    private static final UUID ATTACKER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID TERRITORY_TEAM = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

    private WariumStructuralProtectionRegression() {}

    public static void main(String[] args) {
        check(MineColoniesTerritory.blocks(MineColoniesTerritory.Status.CLAIMED) &&
                        MineColoniesTerritory.blocks(MineColoniesTerritory.Status.UNKNOWN) &&
                        MineColoniesTerritory.blocks(null) &&
                        !MineColoniesTerritory.blocks(MineColoniesTerritory.Status.UNCLAIMED) &&
                        !MineColoniesTerritory.blocks(MineColoniesTerritory.Status.NOT_INSTALLED));
        var colonyReads = new java.util.concurrent.atomic.AtomicInteger();
        java.util.function.BooleanSupplier claimedColony = () -> { colonyReads.incrementAndGet(); return true; };
        check(MineColoniesTerritory.classify(false, true, claimedColony) == MineColoniesTerritory.Status.UNKNOWN &&
                MineColoniesTerritory.classify(false, false, claimedColony) == MineColoniesTerritory.Status.UNKNOWN &&
                MineColoniesTerritory.classify(true, false, claimedColony) == MineColoniesTerritory.Status.NOT_INSTALLED &&
                colonyReads.get() == 0);
        check(MineColoniesTerritory.classify(true, true, claimedColony) == MineColoniesTerritory.Status.CLAIMED &&
                colonyReads.get() == 1 && MineColoniesTerritory.classify(true, true, () -> false) == MineColoniesTerritory.Status.UNCLAIMED);
        check(MineColoniesTerritory.classify(true, true, null) == MineColoniesTerritory.Status.UNKNOWN &&
                MineColoniesTerritory.classify(true, true, () -> { throw new IllegalStateException(); }) == MineColoniesTerritory.Status.UNKNOWN &&
                MineColoniesTerritory.classify(true, true, () -> { throw new NoClassDefFoundError(); }) == MineColoniesTerritory.Status.UNKNOWN);
        var unclaimed = FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.UNCLAIMED);
        var own = territory(true, false);
        var ally = territory(false, true);
        var enemy = territory(false, false);

        check(!FtbTerritoryAdapter.protects(unclaimed, Relation.UNKNOWN, FtbTerritoryAdapter.Action.GENERAL));
        check(!FtbTerritoryAdapter.protects(unclaimed, Relation.UNKNOWN, FtbTerritoryAdapter.Action.PVP));
        check(!FtbTerritoryAdapter.protectsExplosion(unclaimed, false));
        check(FtbTerritoryAdapter.protects(FtbTerritoryAdapter.Territory.state(
                FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN), Relation.ENEMY,
                FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN));
        check(FtbTerritoryAdapter.protects(FtbTerritoryAdapter.Territory.state(
                FtbTerritoryAdapter.Status.MANAGER_UNAVAILABLE), Relation.ENEMY,
                FtbTerritoryAdapter.Action.GENERAL));
        check(FtbTerritoryAdapter.protects(FtbTerritoryAdapter.Territory.state(
                FtbTerritoryAdapter.Status.CHUNK_UNLOADED), Relation.ENEMY,
                FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN));
        check(FtbTerritoryAdapter.protects(FtbTerritoryAdapter.Territory.state(
                FtbTerritoryAdapter.Status.INVALID_POSITION), Relation.ENEMY,
                FtbTerritoryAdapter.Action.GENERAL));

        check(FtbTerritoryAdapter.protects(own, Relation.ENEMY, FtbTerritoryAdapter.Action.GENERAL));
        check(FtbTerritoryAdapter.protects(own, Relation.ENEMY, FtbTerritoryAdapter.Action.PVP));
        check(FtbTerritoryAdapter.protectsExplosion(own, true));
        check(FtbTerritoryAdapter.protects(ally, Relation.ENEMY, FtbTerritoryAdapter.Action.GENERAL));
        check(FtbTerritoryAdapter.protects(ally, Relation.ENEMY, FtbTerritoryAdapter.Action.PVP));
        check(FtbTerritoryAdapter.protectsExplosion(ally, true));

        check(FtbTerritoryAdapter.protects(enemy, Relation.NEUTRAL, FtbTerritoryAdapter.Action.GENERAL));
        check(FtbTerritoryAdapter.protectsExplosion(enemy, false));
        check(!FtbTerritoryAdapter.protects(enemy, Relation.ENEMY, FtbTerritoryAdapter.Action.GENERAL));
        check(!FtbTerritoryAdapter.protects(enemy, Relation.ENEMY, FtbTerritoryAdapter.Action.PVP));
        check(FtbTerritoryAdapter.protectsExplosion(enemy, false));
        check(!FtbTerritoryAdapter.protectsExplosion(enemy, true));

        check(FtbTerritoryAdapter.allowsStructuralWarDamage(enemy, ATTACKER, true, true, true, true));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(enemy, ATTACKER, false, true, true, true));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(enemy, ATTACKER, true, false, true, true));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(enemy, ATTACKER, true, true, false, true));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(enemy, ATTACKER, true, true, true, false));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(own, ATTACKER, true, true, true, true));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(ally, ATTACKER, true, true, true, true));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(unclaimed, ATTACKER, true, true, true, true));
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(enemy, null, true, true, true, true));

        check(FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                ATTACKER, true, true, true, enemy, true)));
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                ATTACKER, false, true, true, enemy, true)));
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                ATTACKER, true, false, true, enemy, true)));
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                ATTACKER, true, true, false, enemy, true)));
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                ATTACKER, true, true, true, own, true)));
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                ATTACKER, true, true, true, enemy, false)));

        check(NativeExplosionProtection.recognizesSourceId("more_missiles:hunter_spear_missile"));
        check(!NativeExplosionProtection.recognizesSourceId("minecraft:tnt"));
        check(!NativeExplosionProtection.recognizesSourceId("wariumce:ir_missile"));
        check(!NativeExplosionProtection.recognizesSourceId(null));
        check(!NativeExplosionProtection.shouldProcessExplosion(true, true, false, null));
        check(NativeExplosionProtection.shouldProcessExplosion(true, true, true, null));
        check(!NativeExplosionProtection.shouldProcessExplosion(true, true, false, "minecraft:creeper"));
        check(NativeExplosionProtection.shouldProcessExplosion(true, true, false,
                "more_missiles:hunter_spear_missile"));
        check(!NativeExplosionProtection.shouldProcessExplosion(true, false, true, null));
        check(!NativeExplosionProtection.shouldProcessExplosion(false, true, true, null));
        var historicalAuthor = UUID.fromString("20000000-0000-4000-8000-000000000002");
        var historicalTag = new net.minecraft.nbt.CompoundTag();
        historicalTag.putUUID("cmiOwner", historicalAuthor);
        historicalTag.putString("cmiIff", "UNIT-7");
        historicalTag.putInt("cmiLaunchAttributionVersion", 1);
        var historicalActor = CombatServices.projectileAuthor(historicalTag);
        var nativeActor = new local.cmi.core.Actor(ATTACKER, "", null);
        var matchingNativeActor = new local.cmi.core.Actor(historicalAuthor, "", null);
        check(NativeExplosionProtection.selectSourceAuthor(historicalTag, matchingNativeActor, true)
                .equals(historicalActor));
        check(NativeExplosionProtection.selectSourceAuthor(historicalTag, null, false).equals(historicalActor));
        check(NativeExplosionProtection.selectSourceAuthor(historicalTag, nativeActor, false)
                .equals(historicalActor));
        check(NativeExplosionProtection.selectSourceAuthor(historicalTag, nativeActor, true) == null);
        var malformedTag = new net.minecraft.nbt.CompoundTag();
        malformedTag.putUUID("cmiOwner", historicalAuthor);
        check(NativeExplosionProtection.selectSourceAuthor(malformedTag, nativeActor, true) == null);
        check(NativeExplosionProtection.selectSourceAuthor(malformedTag, matchingNativeActor, true) == null);
        check(NativeExplosionProtection.selectSourceAuthor(new net.minecraft.nbt.CompoundTag(),
                nativeActor, true).equals(nativeActor));
        check(NativeExplosionProtection.selectSourceAuthor(new net.minecraft.nbt.CompoundTag(),
                nativeActor, false) == null);
        var unknownVersionTag = historicalTag.copy();
        unknownVersionTag.putInt("cmiLaunchAttributionVersion", 2);
        check(NativeExplosionProtection.selectSourceAuthor(unknownVersionTag, matchingNativeActor, true) == null);
        var partialIffTag = new net.minecraft.nbt.CompoundTag();
        partialIffTag.putString("cmiIff", "UNIT-7");
        check(NativeExplosionProtection.selectSourceAuthor(partialIffTag, matchingNativeActor, true) == null);
        check(NativeExplosionProtection.selectSourceAuthor(historicalTag, matchingNativeActor, true)
                .equals(historicalActor));
        check(NativeExplosionProtection.selectSourceAuthor(historicalTag, matchingNativeActor, false)
                .equals(historicalActor));
        check(FtbTerritoryAdapter.protectsNativeExplosion(unclaimed, false) == false);
        check(FtbTerritoryAdapter.protectsNativeExplosion(own, false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(ally, false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(enemy, false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(
                FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN), false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(
                FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.MANAGER_UNAVAILABLE), false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(
                FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.CHUNK_UNLOADED), false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(
                FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.INVALID_RECORD), false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(
                FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.INVALID_POSITION), false));
        check(FtbTerritoryAdapter.protectsNativeExplosion(unclaimed, true));
        check(NativeExplosionProtection.shouldRestrictEntity(true, false, true, true, false, false));
        check(!NativeExplosionProtection.shouldRestrictEntity(true, false, true, true, true, true));
        check(NativeExplosionProtection.shouldRestrictEntity(true, false, false, false, false, false));
        check(NativeExplosionProtection.shouldRestrictEntity(false, false, true, false, false, false));
        check(NativeExplosionProtection.shouldRestrictEntity(false, false, false, false, false, true));
        check(!NativeExplosionProtection.shouldRestrictEntity(false, false, false, false, false, false));
        check(!NativeExplosionProtection.shouldRestrictEntity(false, true, true, false, false, true));
        check(NativeExplosionProtection.preserveOnEntityBudgetOverflow(true));
        check(!NativeExplosionProtection.preserveOnEntityBudgetOverflow(false));

        check(WariumWorldMutationProtection.matchesExplosionCall(null, 4.0, 5.0, 6.0, 3.0f,
                null, new net.minecraft.world.phys.Vec3(4.0, 5.0, 6.0), 3.0f));
        check(!WariumWorldMutationProtection.matchesExplosionCall(null, 4.0, 5.0, 6.0, 3.0f,
                null, new net.minecraft.world.phys.Vec3(4.0, 5.0, 6.5), 3.0f));
        check(!WariumWorldMutationProtection.matchesExplosionCall(null, 4.0, 5.0, 6.0, 3.0f,
                null, new net.minecraft.world.phys.Vec3(4.0, 5.0, 6.0), 3.5f));
        check(WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true, false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(own, true, true, true, false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(ally, true, true, true, false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(enemy, true, true, true, false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, false, true, true, false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, false, true, false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, false, false, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true, true, false, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true, false, true, true));
        check(!WariumWorldMutationProtection.allowsMutation(unclaimed, true, true, true, false, false, false));
        check(!WariumWorldMutationProtection.allowsMutation(null, true, true, true, false, false, true));
        check(WariumWorldMutationProtection.budgetAvailable(0, 0, false));
        check(!WariumWorldMutationProtection.budgetAvailable(WariumWorldMutationProtection.MAX_MUTATIONS, 0, true));
        check(!WariumWorldMutationProtection.budgetAvailable(0,
                WariumWorldMutationProtection.MAX_TERRITORY_CHUNKS, false));
        check(WariumWorldMutationProtection.budgetAvailable(0,
                WariumWorldMutationProtection.MAX_TERRITORY_CHUNKS, true));
        check(WariumWorldMutationProtection.entityEffectCheckAvailable(0,
                WariumWorldMutationProtection.MAX_MILITARY_ENTITY_EFFECT_CHECKS));
        check(!WariumWorldMutationProtection.entityEffectCheckAvailable(
                WariumWorldMutationProtection.MAX_MILITARY_ENTITY_EFFECT_CHECKS,
                WariumWorldMutationProtection.MAX_MILITARY_ENTITY_EFFECT_CHECKS));
        var effectBudget = new WariumWorldMutationProtection.EntityEffectBudget(2);
        check(effectBudget.reserve());
        check(effectBudget.reserve());
        check(!effectBudget.reserve());

        // Unscoped callers of shared procedures (for example Summonator machinery) keep native behavior.
        check(WariumWorldMutationProtection.allowsEntityEffect(false, false, false, true, false, false, true));
        check(WariumWorldMutationProtection.allowsEntityEffect(true, true, false, true, true, true, true));
        check(!WariumWorldMutationProtection.allowsEntityEffect(true, true, false, true, true, false, false));
        check(!WariumWorldMutationProtection.allowsEntityEffect(true, true, false, false, false, false, false));
        check(!WariumWorldMutationProtection.allowsEntityEffect(true, false, false, true, false, false, false));
        check(!WariumWorldMutationProtection.allowsEntityEffect(true, false, false, false, false, false, true));
        check(WariumWorldMutationProtection.allowsEntityEffect(true, false, false, false, false, false, false));
        check(WariumWorldMutationProtection.isMilitaryEmberSource("wariumce:ember_particle_projectile"));
        check(WariumWorldMutationProtection.isMilitaryEmberSource("wariumce:flame_thrower_ember"));
        check(!WariumWorldMutationProtection.isMilitaryEmberSource("wariumce:flare_projectile"));
        check(!WariumWorldMutationProtection.isMilitaryEmberSource("wariumce:jet_exhaust_projectile"));

        var parentScope = new WariumWorldMutationProtection.Scope(null);
        parentScope.author = nativeActor;
        var nestedScope = WariumWorldMutationProtection.operationScope(null, parentScope);
        check(nestedScope.scopedAuthor() == null);
        check(nestedScope.sharesBudgetWith(parentScope));
        check(!nestedScope.sharesBudgetWith(WariumWorldMutationProtection.operationScope(null, null)));

        check(CuttersBlockEditProtection.allowsByPolicy(true, true, true, true, true, false, true, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(false, true, true, true, true, false, true, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, false, true, true, true, false, true, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, true, false, true, true, false, true, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, true, true, false, true, false, true, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, true, true, true, false, false, true, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, true, true, true, true, true, true, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, true, true, true, true, false, false, false, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, true, true, true, true, false, true, true, false));
        check(!CuttersBlockEditProtection.allowsByPolicy(true, true, true, true, true, false, true, false, true));

        // A successful landmine deployment is a world mutation: rejection must skip the procedure tail too.
        int[] placementSideEffects = {0};
        check(!WariumWorldMutationProtection.runAuthorizedMutation(false, () -> placementSideEffects[0]++));
        check(placementSideEffects[0] == 0);
        check(!WariumWorldMutationProtection.runWorldMutationIfAllowed(null,
                net.minecraft.core.BlockPos.ZERO, () -> placementSideEffects[0]++));
        check(placementSideEffects[0] == 0);
        check(WariumWorldMutationProtection.runAuthorizedMutation(true, () -> placementSideEffects[0]++));
        check(placementSideEffects[0] == 1);

        var toxicCloudData = new net.minecraft.nbt.CompoundTag();
        check(WariumWorldMutationProtection.toxicCloudProvenance(toxicCloudData) ==
                WariumWorldMutationProtection.ToxicCloudProvenance.UNMARKED);
        check(!WariumWorldMutationProtection.shouldGuardToxicCloudEffects(
                "com.wariumce.entity.ToxicCloudDetectorEntity", toxicCloudData));
        toxicCloudData.putString("cmiWariumToxicCloudProvenance", "military.v1");
        check(WariumWorldMutationProtection.toxicCloudProvenance(toxicCloudData) ==
                WariumWorldMutationProtection.ToxicCloudProvenance.MILITARY_V1);
        check(WariumWorldMutationProtection.shouldGuardToxicCloudEffects(
                "com.wariumce.entity.ToxicCloudDetectorEntity", toxicCloudData));
        check(!WariumWorldMutationProtection.shouldGuardToxicCloudEffects(
                "com.wariumce.entity.RadioactiveCloudDetectorEntity", toxicCloudData));
        toxicCloudData.putString("cmiWariumToxicCloudProvenance", "future.v9");
        check(WariumWorldMutationProtection.toxicCloudProvenance(toxicCloudData) ==
                WariumWorldMutationProtection.ToxicCloudProvenance.UNKNOWN_MARKER);
        check(WariumWorldMutationProtection.shouldGuardToxicCloudEffects(
                "com.wariumce.entity.ToxicCloudDetectorEntity", toxicCloudData));
        toxicCloudData.putInt("cmiWariumToxicCloudProvenance", 42);
        check(WariumWorldMutationProtection.toxicCloudProvenance(toxicCloudData) ==
                WariumWorldMutationProtection.ToxicCloudProvenance.UNKNOWN_MARKER);
        check(WariumWorldMutationProtection.shouldMarkToxicCloud(true, true, true));
        check(!WariumWorldMutationProtection.shouldMarkToxicCloud(false, true, true));
        check(!WariumWorldMutationProtection.shouldMarkToxicCloud(true, false, true));
        check(!WariumWorldMutationProtection.shouldMarkToxicCloud(true, true, false));

        boolean[] deniedRadiationEffect = {false};
        check(!WariumWorldMutationProtection.allowsEntityEffect(true, false, false,
                true, false, false, true));
        deniedRadiationEffect[0] = !WariumWorldMutationProtection.allowsEntityEffect(
                true, false, false, true, false, false, true);
        check(deniedRadiationEffect[0]);

        WariumWorldMutationProtection.runOperation(null, () -> check(
                WariumWorldMutationProtection.activeScopeDepth() == 1));
        check(WariumWorldMutationProtection.activeScopeDepth() == 0);
        WariumWorldMutationProtection.runUnattributedEntityEffectOperation(null, () -> {
            check(WariumWorldMutationProtection.activeEffectContextDepth() == 1);
            check(WariumWorldMutationProtection.activeScopeDepth() == 1);
            check(WariumWorldMutationProtection.activeEffectAuthor() == null);
        });
        check(WariumWorldMutationProtection.activeEffectContextDepth() == 0);
        check(WariumWorldMutationProtection.activeOriginContextDepth() == 0);
        try {
            WariumWorldMutationProtection.runUnattributedEntityEffectOperation(null, () -> {
                throw new IllegalStateException("deterministic effect scope cleanup");
            });
        } catch (IllegalStateException expected) {
            check(WariumWorldMutationProtection.activeScopeDepth() == 0);
            check(WariumWorldMutationProtection.activeEffectContextDepth() == 0);
        }
        try {
            WariumWorldMutationProtection.runOriginContext(new WariumWorldMutationProtection.OriginContext(
                    null, WariumWorldMutationProtection.Origin.MILITARY_TOXIC_CLOUD), () -> {
                check(WariumWorldMutationProtection.activeOriginContextDepth() == 1);
                throw new IllegalStateException("deterministic origin scope cleanup");
            });
        } catch (IllegalStateException expected) {
            check(WariumWorldMutationProtection.activeOriginContextDepth() == 0);
        }

        System.out.println("Warium structural protection regression passed: " + assertions + " deterministic assertions");
    }

    private static FtbTerritoryAdapter.Territory territory(boolean member, boolean ally) {
        return new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, TERRITORY_TEAM,
                null, member, ally, true, true);
    }

    private static void check(boolean condition) {
        assertions++;
        if (!condition) throw new AssertionError("Warium structural protection assertion " + assertions + " failed");
    }
}
