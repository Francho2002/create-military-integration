package local.cmi.diplomacy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import local.cmi.core.Actor;
import local.cmi.core.CmiData;
import local.cmi.core.DiplomacyProductionTestAccess;
import local.cmi.core.NeutralizationPolicy;
import local.cmi.core.Relation;
import local.cmi.DiplomacyCommandTestAccess;
import net.minecraft.nbt.CompoundTag;

/** Deterministic tests for the exact policy/planning functions called in production; no game is started. */
public final class FtbDiplomacyIntegrationRegression {
    private static int assertions;
    private static final UUID OWNER_A = id("10000000-0000-4000-8000-000000000001");
    private static final UUID OWNER_B = id("20000000-0000-4000-8000-000000000002");
    private static final UUID TEAM_A = id("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID TEAM_B = id("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID TEAM_C = id("cccccccc-cccc-4ccc-8ccc-cccccccccccc");

    private FtbDiplomacyIntegrationRegression() {}

    public static void main(String[] args) throws Exception {
        FtbDiplomacyService.ExpectedState noRelations = new FtbDiplomacyService.ExpectedState(false, false, false, false);
        check(FtbDiplomacyService.authorizeChange(true, true, true, true, true,
                FtbDiplomacyService.Operation.REQUEST_ALLIANCE) == FtbDiplomacyService.ResultCode.OK,
                "owner may edit a current team's diplomacy");
        check(FtbDiplomacyService.authorizeChange(true, true, true, true, true,
                FtbDiplomacyService.Operation.DECLARE_HOSTILITY) == FtbDiplomacyService.ResultCode.OK,
                "officer is authorized by the same production gate");
        check(FtbDiplomacyService.authorizeChange(true, true, false, true, true,
                FtbDiplomacyService.Operation.REQUEST_ALLIANCE) == FtbDiplomacyService.ResultCode.PERMISSION_DENIED,
                "ordinary member cannot modify diplomacy");
        check(FtbDiplomacyService.authorizeChange(true, false, true, true, true,
                FtbDiplomacyService.Operation.REQUEST_ALLIANCE) == FtbDiplomacyService.ResultCode.TEAM_CHANGED,
                "screen identity is rejected after faction change");
        check(FtbDiplomacyService.authorizeChange(true, true, false, true, true,
                FtbDiplomacyService.Operation.SET_NEUTRAL) == FtbDiplomacyService.ResultCode.PERMISSION_DENIED,
                "lost permissions are rechecked when a request arrives");
        check(FtbDiplomacyService.authorizeChange(true, false, true, true, true,
                FtbDiplomacyService.Operation.DECLARE_HOSTILITY) == FtbDiplomacyService.ResultCode.TEAM_CHANGED,
                "manipulated opened-team ID cannot authorize another team");
        check(FtbDiplomacyService.authorizeChange(true, true, true, false, true,
                FtbDiplomacyService.Operation.REQUEST_ALLIANCE) == FtbDiplomacyService.ResultCode.INVALID_TARGET,
                "missing or deleted target is rejected");
        check(FtbDiplomacyService.authorizeChange(true, true, true, true, false,
                FtbDiplomacyService.Operation.REQUEST_ALLIANCE) == FtbDiplomacyService.ResultCode.INVALID_TARGET,
                "a team cannot modify itself as a target");
        check(FtbDiplomacyService.authorizeChange(false, true, true, true, true,
                FtbDiplomacyService.Operation.SET_NEUTRAL) == FtbDiplomacyService.ResultCode.MANAGER_UNAVAILABLE,
                "unavailable FTB manager fails closed");
        check(FtbDiplomacyService.authorizeChange(true, true, true, true, true, null) ==
                        FtbDiplomacyService.ResultCode.INVALID_OPERATION,
                "unknown or malformed operation fails closed");

        FtbDiplomacyService.Declarations otherRelations = new FtbDiplomacyService.Declarations(Set.of(TEAM_C), Set.of());
        var request = FtbDiplomacyService.planChange(otherRelations, TEAM_B,
                FtbDiplomacyService.Operation.REQUEST_ALLIANCE, noRelations, noRelations);
        check(request.result() == FtbDiplomacyService.ResultCode.OK && request.declarations().allied().equals(Set.of(TEAM_C, TEAM_B)) &&
                        request.declarations().hostile().isEmpty(),
                "an alliance request changes only one directed relation and preserves all others");
        check(!request.declarations().allied().contains(TEAM_A),
                "client cannot submit or replace a complete alliance list");

        var pendingRelation = FtbDiplomacyAdapter.resolveSnapshots(OWNER_A, OWNER_B, true, false,
                team(TEAM_A, request.declarations().allied(), Set.of(), false), team(TEAM_B, Set.of(), Set.of(), false),
                Set.of(TEAM_A, TEAM_B, TEAM_C));
        check(pendingRelation == Relation.NEUTRAL,
                "one-sided request remains pending and is never reported as an alliance");
        var accepted = FtbDiplomacyService.planChange(new FtbDiplomacyService.Declarations(Set.of(), Set.of()), TEAM_A,
                FtbDiplomacyService.Operation.ACCEPT_ALLIANCE,
                new FtbDiplomacyService.ExpectedState(false, false, true, false),
                new FtbDiplomacyService.ExpectedState(false, false, true, false));
        check(accepted.result() == FtbDiplomacyService.ResultCode.OK && accepted.declarations().allied().contains(TEAM_A),
                "reciprocal acceptance adds only the accepting team's declaration");
        var reciprocalRelation = FtbDiplomacyAdapter.resolveSnapshots(OWNER_A, OWNER_B, true, false,
                team(TEAM_A, Set.of(TEAM_B), Set.of(), false), team(TEAM_B, Set.of(TEAM_A), Set.of(), false),
                Set.of(TEAM_A, TEAM_B));
        check(reciprocalRelation == Relation.FRIEND,
                "reciprocal declarations produce a confirmed alliance in production relation policy");

        var cancel = FtbDiplomacyService.planChange(new FtbDiplomacyService.Declarations(Set.of(TEAM_B, TEAM_C), Set.of()),
                TEAM_B, FtbDiplomacyService.Operation.CANCEL_ALLIANCE,
                new FtbDiplomacyService.ExpectedState(true, false, false, false),
                new FtbDiplomacyService.ExpectedState(true, false, false, false));
        check(cancel.result() == FtbDiplomacyService.ResultCode.OK && cancel.declarations().allied().equals(Set.of(TEAM_C)),
                "cancelling an alliance removes only that target declaration");
        var hostile = FtbDiplomacyService.planChange(new FtbDiplomacyService.Declarations(Set.of(TEAM_B), Set.of()),
                TEAM_B, FtbDiplomacyService.Operation.DECLARE_HOSTILITY,
                new FtbDiplomacyService.ExpectedState(true, false, false, false),
                new FtbDiplomacyService.ExpectedState(true, false, false, false));
        check(hostile.result() == FtbDiplomacyService.ResultCode.OK && hostile.declarations().hostile().equals(Set.of(TEAM_B)) &&
                        hostile.declarations().allied().isEmpty(),
                "directed hostility replaces the same team's alliance declaration only");
        var directed = FtbDiplomacyAdapter.resolveSnapshots(OWNER_A, OWNER_B, true, false,
                team(TEAM_A, Set.of(), Set.of(TEAM_B), false), team(TEAM_B, Set.of(), Set.of(), false), Set.of(TEAM_A, TEAM_B));
        check(directed == Relation.ENEMY,
                "a directed declaration is ENEMY only for the observing team");
        var neutral = FtbDiplomacyService.planChange(new FtbDiplomacyService.Declarations(Set.of(TEAM_B), Set.of(TEAM_B, TEAM_C)),
                TEAM_B, FtbDiplomacyService.Operation.SET_NEUTRAL,
                new FtbDiplomacyService.ExpectedState(true, true, false, false),
                new FtbDiplomacyService.ExpectedState(true, true, false, false));
        check(neutral.result() == FtbDiplomacyService.ResultCode.OK && neutral.declarations().allied().isEmpty() &&
                        neutral.declarations().hostile().equals(Set.of(TEAM_C)),
                "neutrality clears both conflicting declarations for the target and preserves other relations");
        check(FtbDiplomacyService.planChange(otherRelations, TEAM_B, FtbDiplomacyService.Operation.REQUEST_ALLIANCE,
                        noRelations, new FtbDiplomacyService.ExpectedState(true, false, false, false)).result() ==
                        FtbDiplomacyService.ResultCode.STALE_STATE,
                "optimistic expected-state check rejects stale/concurrent requests");
        check(FtbDiplomacyService.planChange(otherRelations, TEAM_B, null, noRelations, noRelations).result() ==
                        FtbDiplomacyService.ResultCode.INVALID_OPERATION,
                "planner rejects invalid operations instead of persisting them");

        var contradiction = FtbDiplomacyAdapter.resolveSnapshots(OWNER_A, OWNER_B, true, false,
                team(TEAM_A, Set.of(TEAM_B), Set.of(), false), team(TEAM_B, Set.of(), Set.of(TEAM_A), false),
                Set.of(TEAM_A, TEAM_B));
        check(contradiction == Relation.NEUTRAL,
                "contradictory cross-team alliance and hostility declarations remain neutral");
        check(DiplomacyProductionTestAccess.resolveKnownOwnerRelation(OWNER_A, OWNER_B, true, Relation.ENEMY) == Relation.FRIEND,
                "native Better Targeting allied IFF takes precedence over diplomacy");
        check(DiplomacyProductionTestAccess.resolveKnownOwnerRelation(OWNER_A, OWNER_B, false, Relation.NEUTRAL) == Relation.NEUTRAL,
                "Better Targeting ENEMY or absence of an ally signal does not create CMI hostility");

        CmiData legacy = new CmiData();
        legacy.hostile(OWNER_A, OWNER_B, true);
        check(legacy.enemy(OWNER_A, OWNER_B) &&
                        DiplomacyProductionTestAccess.resolveKnownOwnerRelation(OWNER_A, OWNER_B, false, Relation.NEUTRAL) == Relation.NEUTRAL,
                "legacy hostile data remains readable but cannot restore active diplomacy authority");

        CompoundTag shot = new CompoundTag();
        shot.putUUID("cmiOwner", OWNER_A);
        shot.putString("cmiIff", "KX-ALPHA");
        Actor preservedShot = DiplomacyProductionTestAccess.projectileActor(shot, () -> new Actor(OWNER_B, "", null));
        check(OWNER_A.equals(preservedShot.owner()) && "KX-ALPHA".equals(preservedShot.iff()),
                "projectile historical author remains independent of later diplomacy changes");
        check(!NeutralizationPolicy.allows("projectexplosive:unlisted_future_bomb", true) &&
                        !NeutralizationPolicy.allows("projectexplosive:small_bomb", true),
                "diplomacy integration does not grant new neutralization permissions");
        check(DiplomacyProductionTestAccess.engagementDecision(Relation.ENEMY, () -> false),
                "unprotected enemy contacts continue through the production engagement gate");
        check(!DiplomacyProductionTestAccess.engagementDecision(Relation.ENEMY, () -> true),
                "territorial protection blocks an otherwise hostile engagement");
        check(!DiplomacyProductionTestAccess.engagementDecision(Relation.FRIEND, () -> {
                    throw new AssertionError("protected-target lookup must not run for a friend");
                }), "protected-target lookup remains short-circuited for non-enemies");

        check(FtbDiplomacyService.Operation.fromWire(99) == null,
                "unknown wire operation IDs are rejected");
        check(FtbDiplomacyService.MAX_VISIBLE_TEAMS == 256,
                "server response team list has a strict bounded size");
        var cmiRoot = DiplomacyCommandTestAccess.registeredCommands().getRoot().getChild("cmi");
        check(cmiRoot != null && cmiRoot.getChild("hostile") == null && cmiRoot.getChild("hostileuuid") == null,
                "the production-registered Brigadier dispatcher omits both legacy hostility commands");
        String adapterSource = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java"));
        check(adapterSource.contains("getTeamForPlayerID(owner)") && !adapterSource.contains("getPlayerTeamForPlayerID") &&
                        adapterSource.contains("manager.getTeams()"),
                "production resolves effective FTB teams and the bulk adapter takes one team-list snapshot");
        String serviceSource = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyService.java"));
        check(serviceSource.contains("syncOnePropertyToTeam(FtbDiplomacyProperties.ALLIED_TEAMS") &&
                        serviceSource.contains("syncOnePropertyToTeam(FtbDiplomacyProperties.HOSTILE_TEAMS"),
                "property changes use FTB's explicit team synchronization APIs");
        check(serviceSource.contains("getProperty(FtbDiplomacyProperties.ALLIED_TEAMS)") &&
                        serviceSource.contains("getProperty(FtbDiplomacyProperties.HOSTILE_TEAMS)"),
                "service reads and changes only the two registered FTB diplomatic properties");

        System.out.println("FTB diplomacy integration regression passed: " + assertions + " deterministic assertions");
    }

    private static FtbDiplomacyAdapter.TeamSnapshot team(UUID id, Set<UUID> allies, Set<UUID> hostile, boolean nativeAlly) {
        return new FtbDiplomacyAdapter.TeamSnapshot(id, true, allies, hostile, Set.of(), nativeAlly);
    }

    private static UUID id(String value) { return UUID.fromString(value); }

    private static void check(boolean value, String label) {
        assertions++;
        if (!value) throw new AssertionError(label);
    }
}
