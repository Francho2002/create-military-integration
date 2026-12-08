package local.cmi.diplomacy;

import java.util.UUID;
import java.util.Set;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import local.cmi.core.Relation;

/** Deterministic tests for the operational classification and team policy contract; no game is started. */
public final class FtbOperationalPolicyRegression {
    private static int assertions;
    private static final UUID DEFENDER = id("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID INTRUDER = id("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID OWNER = id("10000000-0000-4000-8000-000000000001");
    private static final UUID ORDINARY_MEMBER = id("10000000-0000-4000-8000-000000000002");
    private static final ChunkPos CLAIMED_POS = new ChunkPos(12, -7);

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
        UUID otherOwner = INTRUDER;
        ClaimedChunk claim = FtbTerritoryRegression.claimForPlayers(Level.OVERWORLD, CLAIMED_POS, DEFENDER,
                Set.of(OWNER, ORDINARY_MEMBER), Set.of(), true, true);
        FTBChunksAPI.API api = FtbTerritoryRegression.api(true, requested ->
                requested.x() == CLAIMED_POS.x && requested.z() == CLAIMED_POS.z ? claim : null);
        var defenderView = FtbTerritoryAdapter.lookup(api, Level.OVERWORLD, CLAIMED_POS, true, OWNER);
        var intruderView = FtbTerritoryAdapter.lookup(api, Level.OVERWORLD, CLAIMED_POS, true, otherOwner);
        check(defenderView.teamMember() && defenderView.ally(),
                "FTB Chunks API proxy reproduces its bytecode behavior: a defender member is also an ally");
        check(!intruderView.teamMember() && !intruderView.ally(),
                "intruder API view independently reports no membership or native ally protection");
        check(FtbTerritoryAdapter.defensiveCombatDecision(defenderView, intruderView, OWNER, otherOwner,
                        true, true, Relation.ENEMY, true, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "owner/member may defend their own team claim although FTB also reports ally=true");
        var ordinaryMemberView = FtbTerritoryAdapter.lookup(api, Level.OVERWORLD, CLAIMED_POS, true, ORDINARY_MEMBER);
        check(FtbTerritoryAdapter.defensiveCombatDecision(ordinaryMemberView, intruderView, ORDINARY_MEMBER, otherOwner,
                        true, true, Relation.ENEMY, true, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "ordinary member of the defending faction may defend their team's claim");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView, intruderView, OWNER, otherOwner,
                        true, false, Relation.ENEMY, true, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "defender from a different effective faction is rejected");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView,
                        new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, DEFENDER, null,
                                false, true, true, true), OWNER, otherOwner, true, true, Relation.FRIEND, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "a native-ally intruder remains protected even during an incoming hostile declaration");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView, intruderView, OWNER, otherOwner,
                        false, true, Relation.ENEMY, true, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "provisional or unknown Sable ownership cannot authorize defense");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView, intruderView, OWNER, otherOwner,
                        true, true, Relation.NEUTRAL, true, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "contradictory or allied diplomacy cannot be overridden by the territorial policy");

        var outsideClaim = FtbTerritoryAdapter.lookup(api, Level.OVERWORLD,
                new ChunkPos(CLAIMED_POS.x + 1, CLAIMED_POS.z), true, otherOwner);
        check(outsideClaim.status() == FtbTerritoryAdapter.Status.UNCLAIMED &&
                        !FtbTerritoryAdapter.defensiveCombatDecision(defenderView, outsideClaim, OWNER, otherOwner,
                                true, true, Relation.ENEMY, true,
                                FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "authorization follows the intruder's physical position and ends after leaving, even if defenders stay home");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView, intruderView, OWNER, otherOwner,
                        true, true, Relation.ENEMY, true, FtbDiplomacyProperties.TerritorialPolicy.WARNING),
                "WARNING identifies an incursion but does not authorize defense");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView, intruderView, OWNER, otherOwner,
                        true, true, Relation.ENEMY, true, FtbDiplomacyProperties.TerritorialPolicy.OPEN),
                "OPEN does not authorize contextual defense");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView, intruderView, OWNER, otherOwner,
                        true, true, Relation.ENEMY, false, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "removing incoming hostility immediately removes contextual authority");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(defenderView,
                        FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN),
                        OWNER, otherOwner, true, true, Relation.UNKNOWN, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "unknown territorial owner fails closed");
        var changedOwner = new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, INTRUDER, null,
                true, true, true, true);
        check(!FtbTerritoryAdapter.defensiveCombatDecision(changedOwner, intruderView, OWNER, otherOwner,
                        true, false, Relation.ENEMY, true, FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "a changed territorial owner no longer matches the defender's current faction");
        check(FtbTerritoryAdapter.protectsExplosion(defenderView, false),
                "territorial policy never authorizes structural damage without bilateral war");
        check(!FtbTerritoryAdapter.protectsExplosion(claimed(false, false), true) &&
                        FtbTerritoryAdapter.protectsExplosion(claimed(false, false), false),
                "only the independent reciprocal-war check can authorize structural damage");
        check(local.cmi.core.CombatServices.independentProtectionBlocks(true, false) &&
                        local.cmi.core.CombatServices.independentProtectionBlocks(false, true),
                "defensive context does not bypass MineColonies or independent IFF protections");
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
