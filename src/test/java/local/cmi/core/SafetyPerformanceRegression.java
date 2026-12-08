package local.cmi.core;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.FtbTerritoryAdapter;
import local.cmi.diplomacy.OperationalState;
import local.cmi.mixin.safety.FireAuthorization;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import com.mrvew.firecontrol.iff.Iff;

/** Deterministic regression for scoped safety state, fresh authorization and bounded work. */
public final class SafetyPerformanceRegression {
    private static int assertions;
    private static final UUID OWNER_A = id("10000000-0000-4000-8000-000000000001");
    private static final UUID OWNER_B = id("20000000-0000-4000-8000-000000000002");
    private static final UUID PLATFORM = id("30000000-0000-4000-8000-000000000003");
    private static final UUID TARGET = id("40000000-0000-4000-8000-000000000004");

    private SafetyPerformanceRegression() {}

    public static void main(String[] args) {
        authorizationScopeLifecycle();
        scopedQueryCounts();
        deterministicBudgets();
        trajectoryInputValidation();
        currentOperationalEvidence();
        territorialTransitAndStructuralPolicy();
        warningAndNativeIff();
        warningStorageBound();
        System.out.println("Safety/performance regression passed: " + assertions + " deterministic assertions");
    }

    private static void authorizationScopeLifecycle() {
        Object computer = new Object();
        Object nestedComputer = new Object();
        check(!FireAuthorization.permits(null), "a null firing context never receives authorization");
        check(!FireAuthorization.permits(computer), "authorization is absent outside the exact firing scope");

        AtomicInteger calls = new AtomicInteger();
        FireAuthorization.run(computer, () -> {
            check(FireAuthorization.permits(computer), "the matching synchronous fire scope is permitted");
            check(!FireAuthorization.permits(nestedComputer), "a different firing component cannot borrow the scope");
            FireAuthorization.run(nestedComputer, () -> {
                check(FireAuthorization.permits(nestedComputer) && !FireAuthorization.permits(computer),
                        "nested authorization is bound to the innermost component");
            });
            check(FireAuthorization.permits(computer) && !FireAuthorization.permits(nestedComputer),
                    "the outer authorization is restored after a nested call");
            calls.incrementAndGet();
        });
        check(calls.get() == 1 && !FireAuthorization.permits(computer),
                "normal return clears the temporary authorization");

        boolean[] nullCallback = {false};
        FireAuthorization.run(null, () -> nullCallback[0] = true);
        FireAuthorization.run(computer, null);
        check(!nullCallback[0] && !FireAuthorization.permits(computer),
                "null context or callback cannot leave an authorization scope");
        try {
            FireAuthorization.run(computer, () -> { throw new IllegalStateException("fixture"); });
            throw new AssertionError("fixture exception did not propagate");
        } catch (IllegalStateException expected) {
            check(!FireAuthorization.permits(computer), "exceptional return clears the temporary authorization");
        }
    }

    private static void scopedQueryCounts() {
        ScopedSafetyQueries operation = new ScopedSafetyQueries();
        AtomicInteger blockReads = new AtomicInteger();
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(5, 70, 9);
        check(operation.isUnprotected(mutable, () -> { blockReads.incrementAndGet(); return true; }),
                "a successful current-operation protection read is returned");
        mutable.set(99, 70, 99);
        check(operation.isUnprotected(new BlockPos(5, 70, 9), () -> {
                    blockReads.incrementAndGet(); return false;
                }), "BlockPos cache keys are immutable snapshots");
        check(blockReads.get() == 1 && operation.protectedReads() == 1 && operation.cacheHits() == 1,
                "repeated identical protection reads are reduced to one physical lookup");

        AtomicInteger claimReads = new AtomicInteger();
        ChunkPos chunk = new ChunkPos(-3, 8);
        check(operation.isUnclaimed(chunk, () -> { claimReads.incrementAndGet(); return true; }) &&
                        operation.isUnclaimed(new ChunkPos(-3, 8), () -> {
                            claimReads.incrementAndGet(); return false;
                        }), "claim memoization is scoped by the FTB chunk key");
        check(claimReads.get() == 1 && operation.territoryReads() == 1 && operation.cacheHits() == 2,
                "one operation reuses one read for each identical physical query");

        ScopedSafetyQueries nextOperation = new ScopedSafetyQueries();
        check(!nextOperation.isUnclaimed(chunk, () -> { claimReads.incrementAndGet(); return false; }) &&
                        claimReads.get() == 2 && nextOperation.territoryReads() == 1,
                "a new operation rereads current territory instead of retaining authority");
        AtomicInteger transitReads = new AtomicInteger();
        ChunkPos transitChunk = new ChunkPos(5, -4);
        check(operation.isTransitUnprotected(transitChunk, () -> { transitReads.incrementAndGet(); return true; }) &&
                        operation.isTransitUnprotected(new ChunkPos(5, -4), () -> {
                            transitReads.incrementAndGet(); return false;
                        }) && transitReads.get() == 1,
                "same-chunk territorial and native protection reads are reused within one corridor operation");
        check(nextOperation.isTransitUnprotected(transitChunk, () -> {
                    transitReads.incrementAndGet(); return true;
                }) && transitReads.get() == 2,
                "a later corridor operation performs a fresh territory read rather than retaining authority");
        check(!nextOperation.isUnprotected(null, () -> true) &&
                        !nextOperation.isUnclaimed(null, () -> true) &&
                        !nextOperation.isTransitUnprotected(null, () -> true) &&
                        !nextOperation.isUnprotected(new BlockPos(0, 0, 0), () -> { throw new IllegalStateException(); }),
                "invalid or failed protection reads fail closed");
    }

    private static void deterministicBudgets() {
        SafetyQueryBudget budget = new SafetyQueryBudget(12_000);
        check(budget.consume(11_999) && budget.remaining() == 1,
                "geometry work remains within the declared 12,000-unit operation bound");
        check(budget.consume(1) && budget.used() == 12_000 && !budget.consume(1) && budget.remaining() == 0,
                "the work budget rejects the first operation beyond its limit");
        check(!budget.consume(-1), "negative work cannot corrupt the query budget");
        SafetyQueryBudget zero = new SafetyQueryBudget(0);
        check(zero.consume(0) && !zero.consume(1), "zero budget permits no query work");
    }

    private static void trajectoryInputValidation() {
        Actor actor = new Actor(OWNER_A, "IFF-A", PLATFORM);
        List<Vec3> valid = List.of(new Vec3(0, 70, 0), new Vec3(10, 70, 0));
        check(TrajectorySafety.validInput(actor, valid, 1.5), "finite bounded trajectory input remains accepted");
        check(!TrajectorySafety.validInput(null, valid, 1.5) &&
                        !TrajectorySafety.validInput(new Actor(null, "", null), valid, 1.5),
                "missing or unattributed actor identity rejects trajectory evaluation");
        check(!TrajectorySafety.validInput(actor, null, 1) &&
                        !TrajectorySafety.validInput(actor, List.of(new Vec3(0, 0, 0)), 1),
                "missing or undersized paths are rejected");
        check(!TrajectorySafety.validInput(actor, List.of(new Vec3(0, 0, 0), new Vec3(Double.NaN, 0, 0)), 1) &&
                        !TrajectorySafety.validInput(actor, List.of(new Vec3(0, 0, 0), new Vec3(30_000_000, 0, 0)), 1),
                "non-finite and out-of-world positions are rejected");
        check(!TrajectorySafety.validInput(actor, valid, Double.NaN) &&
                        !TrajectorySafety.validInput(actor, valid, -1) &&
                        !TrajectorySafety.validInput(actor, valid, 64.01),
                "invalid blast radii are rejected");
        List<Vec3> oversized = new ArrayList<>(6_002);
        for (int i = 0; i < 6_002; i++) oversized.add(new Vec3(i, 70, 0));
        check(!TrajectorySafety.validInput(actor, oversized, 1),
                "path point count remains bounded before any world query");
    }

    private static void currentOperationalEvidence() {
        OperationalCore.Decision defensive = evaluate(base().build());
        check(defensive.state() == OperationalState.HOSTILE_INTRUDER && defensive.combatAuthorized(),
                "current DEFENSIVE policy may authorize only the accredited intruder target");
        check(!defensive.transitAuthorized() && !defensive.structuralDamageAuthorized() &&
                        !defensive.neutralizationAuthorized(),
                "combat authorization does not imply transit, structural damage or neutralization");

        check(!evaluate(base().targetCurrent(false).build()).combatAuthorized(),
                "removed target revokes the previously available authorization");
        check(!evaluate(base().incoming(false).build()).combatAuthorized(),
                "revoked directed hostility removes contextual defense immediately");
        check(!evaluate(base().policy(FtbDiplomacyProperties.TerritorialPolicy.WARNING).build()).combatAuthorized(),
                "policy change from DEFENSIVE to WARNING revokes contextual combat permission");
        check(!evaluate(base().policy(FtbDiplomacyProperties.TerritorialPolicy.OPEN).build()).combatAuthorized(),
                "OPEN policy does not grant defensive combat authority");
        check(!evaluate(base().claimOwnerChanged(true).build()).combatAuthorized(),
                "territory ownership change revokes the target-specific defense exception");
        check(!evaluate(base().ally(true).build()).combatAuthorized(),
                "new native or diplomatic ally evidence protects the target");
        check(!evaluate(base().contradictory(true).build()).combatAuthorized(),
                "contradictory diplomacy fails closed");
        check(!evaluate(base().territoryKnown(false).build()).combatAuthorized(),
                "unknown territory cannot authorize combat");

        OperationalCore.Decision warTransit = evaluate(base().outgoing(true).war(true)
                .insideClaim(false).build());
        check(warTransit.state() == OperationalState.ENEMY && warTransit.transitAuthorized(),
                "fresh bilateral war may retain its existing transit classification in known territory");
        check(!warTransit.structuralDamageAuthorized() && !warTransit.neutralizationAuthorized(),
                "operational war classification is not itself structural or neutralization permission");
        OperationalCore.Decision protectedThirdParty = evaluate(base().outgoing(true).war(true)
                .insideClaim(false).protectedTerritory(true).build());
        check(!protectedThirdParty.transitAuthorized() && !protectedThirdParty.combatAuthorized(),
                "a protected third-party territory remains protected during an unrelated war");

        var targetReference = new BetterTargetingContactAdapter.TargetReference(
                new TargetId(TargetId.Kind.ENTITY, TARGET), false);
        check(BetterTargetingContactAdapter.finalAuthorization(targetReference, true, defensive),
                "the final Better Targeting gate accepts only the exact currently authorized target");
        check(!BetterTargetingContactAdapter.finalAuthorization(targetReference, false, defensive) &&
                        !BetterTargetingContactAdapter.finalAuthorization(targetReference, true, protectedThirdParty),
                "stale identity or territorial changes revoke the final fire decision before FireAuthorization");
    }

    private static void territorialTransitAndStructuralPolicy() {
        var own = new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, OWNER_A, null,
                true, true, true, false);
        check(FtbTerritoryAdapter.allowsOwnClaimTransit(own, true, true, true, false),
                "a contextual target authorization can traverse only the actor's current effective own claim");
        check(!FtbTerritoryAdapter.allowsOwnClaimTransit(own, false, true, true, false) &&
                        !FtbTerritoryAdapter.allowsOwnClaimTransit(own, true, false, true, false),
                "unconfirmed systems and targets without current authorization cannot use the own-claim exception");
        check(!FtbTerritoryAdapter.allowsOwnClaimTransit(own, true, true, false, false) &&
                        !FtbTerritoryAdapter.allowsOwnClaimTransit(own, true, true, true, true),
                "effective-team mismatch and independent protections deny own-claim transit");
        for (FtbTerritoryAdapter.Status status : List.of(FtbTerritoryAdapter.Status.UNCLAIMED,
                FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN, FtbTerritoryAdapter.Status.MANAGER_UNAVAILABLE,
                FtbTerritoryAdapter.Status.CHUNK_UNLOADED, FtbTerritoryAdapter.Status.INVALID_POSITION)) {
            var unknown = new FtbTerritoryAdapter.Territory(status, null, null, false, false, false, false);
            check(!FtbTerritoryAdapter.allowsOwnClaimTransit(unknown, true, true, true, false),
                    "non-owned or indeterminate territory cannot receive a transit exception: " + status);
        }

        var hostileClaim = new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, OWNER_B, null,
                false, false, true, false);
        check(FtbTerritoryAdapter.allowsStructuralWarDamage(hostileClaim, OWNER_A, true, true, true, true),
                "structural permission requires an accredited action and current bilateral war on that claim");
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(hostileClaim, OWNER_A, true, true, true, false) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(hostileClaim, OWNER_A, false, true, true, true) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(hostileClaim, OWNER_A, true, false, true, true) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(hostileClaim, OWNER_A, true, true, false, true),
                "structural authorization is revoked by ended war, missing attribution, wrong dimension, or invalid position");
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(own, OWNER_A, true, true, true, true) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(
                                new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, OWNER_B, null,
                                        false, true, true, false), OWNER_A, true, true, true, true),
                "own, allied, and third-party claims remain structurally protected");

        check(PlotGeometryBounds.blocks(false, true) && !PlotGeometryBounds.blocks(true, true),
                "transit evidence does not remove physical collision checks for protected hulls");
        check(!evaluate(base().build()).structuralDamageAuthorized() &&
                        !evaluate(base().build()).neutralizationAuthorized(),
                "combat or transit authorization never implies structural damage or neutralization");
        check(!TrajectorySafety.validInput(new Actor(OWNER_A, "", PLATFORM),
                        List.of(new Vec3(0, 70, 0), new Vec3(Double.POSITIVE_INFINITY, 70, 0)), 0.5),
                "indeterminate corridor geometry remains fail-closed");
    }

    private static void warningAndNativeIff() {
        check(FtbTerritoryAdapter.warningRequired(OperationalState.HOSTILE_INTRUDER,
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING),
                "an operational hostile incursion under WARNING requires the existing rate-limited notice");
        check(!FtbTerritoryAdapter.warningRequired(OperationalState.HOSTILE_INTRUDER,
                        FtbDiplomacyProperties.TerritorialPolicy.OPEN) &&
                        !FtbTerritoryAdapter.warningRequired(OperationalState.HOSTILE_INTRUDER,
                                FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE) &&
                        !FtbTerritoryAdapter.warningRequired(OperationalState.NEUTRAL,
                                FtbDiplomacyProperties.TerritorialPolicy.WARNING),
                "WARNING notice gating does not create a global monitor or notify unrelated states");

        Iff.Allegiance evidence = new Iff.Allegiance(OWNER_A, "Owner A", java.util.Set.of("Friend"),
                java.util.Set.of(OWNER_B), "IFF-A");
        check(CombatServices.nativeAllegianceMatches(new Actor(OWNER_A, "IFF-A", null), evidence) &&
                        !CombatServices.nativeAllegianceMatches(new Actor(OWNER_B, "IFF-A", null), evidence),
                "native IFF evidence remains bound to its current owner identity");
    }

    private static void warningStorageBound() {
        BoundedWarningLimiter<Integer> limiter = new BoundedWarningLimiter<>(1_024, 60_000);
        for (int key = 0; key < 1_024; key++)
            check(limiter.tryAcquire(key, 1_000), "warning key " + key + " fits below the hard cap");
        check(limiter.size() == 1_024 && !limiter.tryAcquire(1_024, 1_000) && limiter.size() == 1_024,
                "the 1,024-key warning store rejects growth instead of merely pruning occasionally");
        check(!limiter.tryAcquire(0, 59_999) && limiter.tryAcquire(0, 61_000) && limiter.size() == 1_024,
                "existing warning keys remain rate limited while permitted refreshes preserve the hard cap");
        check(limiter.tryAcquire(1_024, 181_000) && limiter.size() <= 1_024,
                "expired keys are reclaimed before admitting a new warning key");
        limiter.clear();
        check(limiter.size() == 0, "server shutdown clears the bounded warning store");
    }

    private static OperationalCore.Decision evaluate(OperationalCore.Evidence evidence) {
        return OperationalCore.evaluate(evidence);
    }

    private static Builder base() { return new Builder(); }

    private static final class Builder {
        private boolean targetCurrent = true;
        private boolean incoming = true;
        private boolean outgoing;
        private boolean war;
        private boolean contradictory;
        private boolean territoryKnown = true;
        private boolean insideClaim = true;
        private boolean targetAlly;
        private boolean defensiveAllowed = true;
        private boolean protectedTerritory;
        private FtbDiplomacyProperties.TerritorialPolicy policy = FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE;

        Builder targetCurrent(boolean value) { targetCurrent = value; return this; }
        Builder incoming(boolean value) { incoming = value; return this; }
        Builder outgoing(boolean value) { outgoing = value; return this; }
        Builder war(boolean value) { war = value; return this; }
        Builder contradictory(boolean value) { contradictory = value; return this; }
        Builder territoryKnown(boolean value) { territoryKnown = value; return this; }
        Builder insideClaim(boolean value) { insideClaim = value; return this; }
        Builder ally(boolean value) { targetAlly = value; return this; }
        Builder policy(FtbDiplomacyProperties.TerritorialPolicy value) {
            policy = value;
            defensiveAllowed = value == FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE;
            return this;
        }
        Builder claimOwnerChanged(boolean value) {
            insideClaim = !value;
            defensiveAllowed = !value;
            protectedTerritory = value;
            return this;
        }
        Builder protectedTerritory(boolean value) { protectedTerritory = value; return this; }

        OperationalCore.Evidence build() {
            Relation relation = targetAlly ? Relation.FRIEND : outgoing ? Relation.ENEMY : Relation.NEUTRAL;
            boolean reciprocalWar = war && outgoing && incoming;
            return new OperationalCore.Evidence(
                    new TargetId(TargetId.Kind.ENTITY, TARGET), targetCurrent,
                    new OperationalCore.Identity(OWNER_A, PLATFORM, true),
                    new OperationalCore.Identity(OWNER_B, null, true),
                    new OperationalCore.Diplomacy(true, relation, outgoing, incoming, reciprocalWar, contradictory),
                    new OperationalCore.Territory(territoryKnown, insideClaim, targetAlly, policy, defensiveAllowed),
                    new OperationalCore.Protection(false, false, false, protectedTerritory), false);
        }
    }

    private static UUID id(String value) { return UUID.fromString(value); }
    private static void check(boolean result, String message) {
        assertions++;
        if (!result) throw new AssertionError(message);
    }
}
