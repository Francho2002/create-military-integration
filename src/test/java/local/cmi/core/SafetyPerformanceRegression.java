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
        warningAndNativeIff();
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
        check(!nextOperation.isUnprotected(null, () -> true) &&
                        !nextOperation.isUnclaimed(null, () -> true) &&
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
