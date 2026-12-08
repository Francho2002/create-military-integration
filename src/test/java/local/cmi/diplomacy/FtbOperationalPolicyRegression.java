package local.cmi.diplomacy;

import java.util.UUID;
import local.cmi.core.Relation;

/** Deterministic tests for the operational classification and team policy contract; no game is started. */
public final class FtbOperationalPolicyRegression {
    private static int assertions;
    private static final UUID DEFENDER = id("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID INTRUDER = id("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID OWNER = id("10000000-0000-4000-8000-000000000001");

    private FtbOperationalPolicyRegression() {}

    public static void main(String[] args) throws Exception {
        operationalStates();
        defensivePolicy();
        policyAuthorizationAndPersistenceContract();
        notificationRateLimit();
        System.out.println("FTB operational policy regression passed: " + assertions + " deterministic assertions");
    }

    private static void operationalStates() {
        var land = claimed(false, false);
        check(FtbTerritoryAdapter.classifyOperational(land, Relation.NEUTRAL, false, false,
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING) == OperationalState.NEUTRAL,
                "mutual neutrality remains neutral");
        check(FtbTerritoryAdapter.classifyOperational(land, Relation.ENEMY, false, true,
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING) == OperationalState.HOSTILE_INTRUDER,
                "one-sided hostile entry is contextual under WARNING, not a bilateral enemy state");
        check(FtbTerritoryAdapter.classifyOperational(land, Relation.ENEMY, false, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE) == OperationalState.HOSTILE_INTRUDER,
                "DEFENSIVE still classifies the intrusion before action authorization");
        check(FtbTerritoryAdapter.classifyOperational(land, Relation.ENEMY, false, true,
                        FtbDiplomacyProperties.TerritorialPolicy.OPEN) == OperationalState.NEUTRAL,
                "OPEN allows the incursion without granting a defensive state");
        check(FtbTerritoryAdapter.classifyOperational(land, Relation.NEUTRAL, true, true,
                        FtbDiplomacyProperties.TerritorialPolicy.OPEN) == OperationalState.ENEMY,
                "bilateral war is ENEMY independently of territorial policy");
        check(FtbTerritoryAdapter.classifyOperational(claimed(true, false), Relation.ENEMY, true, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE) == OperationalState.FRIENDLY,
                "own members retain friendly precedence over hostility");
        check(FtbTerritoryAdapter.classifyOperational(claimed(false, true), Relation.ENEMY, true, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE) == OperationalState.FRIENDLY,
                "allies retain friendly precedence over hostility");
        check(FtbTerritoryAdapter.classifyOperational(
                        FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN),
                        Relation.UNKNOWN, false, false, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE) ==
                        OperationalState.UNKNOWN,
                "unresolvable territory identity remains unknown and restrictive");
        check(FtbTerritoryAdapter.classifyOperational(land, Relation.UNKNOWN, false, false,
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING) == OperationalState.UNKNOWN,
                "unresolvable diplomacy remains unknown");
        check(FtbTerritoryAdapter.classifyOperational(
                        FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.UNCLAIMED),
                        Relation.UNKNOWN, false, false, FtbDiplomacyProperties.TerritorialPolicy.WARNING) ==
                        OperationalState.NEUTRAL,
                "unclaimed space has no incursion state");

        // This classification is a separate contract; the directional Relation result is not rewritten.
        Relation directional = FtbDiplomacyAdapter.resolveSnapshots(OWNER, id("20000000-0000-4000-8000-000000000002"),
                true, false,
                new FtbDiplomacyAdapter.TeamSnapshot(DEFENDER, true, java.util.Set.of(), java.util.Set.of(), java.util.Set.of(), false),
                new FtbDiplomacyAdapter.TeamSnapshot(INTRUDER, true, java.util.Set.of(), java.util.Set.of(DEFENDER), java.util.Set.of(), false),
                java.util.Set.of(DEFENDER, INTRUDER));
        check(directional == Relation.NEUTRAL &&
                        FtbTerritoryAdapter.classifyOperational(land, Relation.ENEMY, false, true,
                                FtbDiplomacyProperties.TerritorialPolicy.WARNING) == OperationalState.HOSTILE_INTRUDER,
                "contextual intrusion does not mutate the diplomatic Relation enum");
    }

    private static void defensivePolicy() {
        var ownLand = claimed(true, false);
        UUID otherOwner = id("20000000-0000-4000-8000-000000000002");
        check(FtbTerritoryAdapter.defensiveCombatDecision(ownLand, OWNER, otherOwner, true, true, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "DEFENSIVE policy allows contextual defense on the defender's own claim");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(ownLand, OWNER, otherOwner, true, true, true,
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING),
                "WARNING identifies an incursion but does not authorize defense");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(ownLand, OWNER, otherOwner, true, true, true,
                        FtbDiplomacyProperties.TerritorialPolicy.OPEN),
                "OPEN does not authorize contextual defense");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(ownLand, OWNER, otherOwner, true, true, false,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "revoked hostility immediately removes contextual authority");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(ownLand, OWNER, otherOwner, false, true, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "unconfirmed Sable identity cannot receive defensive authority");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(claimed(false, false), OWNER, otherOwner, true, false, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "defensive authority does not extend outside the defender's own claim");
        check(FtbTerritoryAdapter.protectsExplosion(ownLand, false),
                "territorial policy never authorizes structural damage without bilateral war");
        check(!FtbTerritoryAdapter.protectsExplosion(claimed(false, false), true),
                "only the independent reciprocal-war check can authorize structural damage");
    }

    private static void policyAuthorizationAndPersistenceContract() throws Exception {
        var warning = FtbDiplomacyProperties.TerritorialPolicy.WARNING;
        var open = FtbDiplomacyProperties.TerritorialPolicy.OPEN;
        var defensive = FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE;
        check(FtbDiplomacyService.authorizeTerritorialPolicy(true, true, true, true, warning, open) ==
                        FtbDiplomacyService.ResultCode.OK,
                "owner/officer may change only the opened current team's policy");
        check(FtbDiplomacyService.authorizeTerritorialPolicy(true, true, false, true, warning, open) ==
                        FtbDiplomacyService.ResultCode.PERMISSION_DENIED,
                "ordinary members cannot change territorial policy");
        check(FtbDiplomacyService.authorizeTerritorialPolicy(true, false, true, true, warning, open) ==
                        FtbDiplomacyService.ResultCode.TEAM_CHANGED,
                "a faction change invalidates the open panel identity");
        check(FtbDiplomacyService.authorizeTerritorialPolicy(true, true, true, false, warning, open) ==
                        FtbDiplomacyService.ResultCode.INVALID_TARGET,
                "a client cannot change another team's policy");
        check(FtbDiplomacyService.authorizeTerritorialPolicy(false, true, true, true, warning, open) ==
                        FtbDiplomacyService.ResultCode.MANAGER_UNAVAILABLE,
                "unavailable FTB manager fails closed");
        check(FtbDiplomacyService.authorizeTerritorialPolicy(true, true, true, true, null, open) ==
                        FtbDiplomacyService.ResultCode.INVALID_POLICY,
                "missing policy values are rejected");
        check(FtbDiplomacyService.planTerritorialPolicy(warning, warning, defensive) ==
                        FtbDiplomacyService.ResultCode.OK &&
                        FtbDiplomacyService.planTerritorialPolicy(open, warning, defensive) ==
                                FtbDiplomacyService.ResultCode.STALE_STATE &&
                        FtbDiplomacyService.planTerritorialPolicy(warning, warning, warning) ==
                                FtbDiplomacyService.ResultCode.NO_CHANGE,
                "policy changes use optimistic state checks and do not overwrite concurrent edits");
        check(FtbDiplomacyProperties.TERRITORIAL_POLICY.getDefaultValue().equals("WARNING") &&
                        !FtbDiplomacyProperties.TERRITORIAL_POLICY.isPlayerEditable() &&
                        FtbDiplomacyProperties.TerritorialPolicy.fromStored("invalid") == warning,
                "FTB property defaults safely, is not generically editable, and invalid values fail to WARNING");
        String service = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/local/cmi/diplomacy/FtbDiplomacyService.java"));
        check(service.contains("own.setProperty(FtbDiplomacyProperties.TERRITORIAL_POLICY") &&
                        service.contains("own.syncOnePropertyToTeam(FtbDiplomacyProperties.TERRITORIAL_POLICY") &&
                        !service.contains("CmiData.enemy("),
                "production persists and synchronizes policy through FTB without changing diplomacy declarations");
        String property = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/local/cmi/diplomacy/FtbDiplomacyProperties.java"));
        check(property.contains("event.add(TERRITORIAL_POLICY)"),
                "FTB COLLECT_PROPERTIES includes the native policy property");
    }

    private static void notificationRateLimit() {
        check(FtbTerritoryAdapter.warningDue(null, 1_000L), "first WARNING notification is eligible");
        check(!FtbTerritoryAdapter.warningDue(1_000L, 60_999L), "repeated incursions are rate-limited for one minute");
        check(FtbTerritoryAdapter.warningDue(1_000L, 61_000L), "a later incursion can notify after the interval");
        check(!FtbTerritoryAdapter.warningDue(61_000L, 60_000L), "clock rollback does not bypass the warning limit");
    }

    private static FtbTerritoryAdapter.Territory claimed(boolean member, boolean ally) {
        return new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, DEFENDER, null,
                member, ally, true, true);
    }

    private static UUID id(String value) { return UUID.fromString(value); }

    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
}
