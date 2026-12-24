package local.cmi.diplomacy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import io.netty.buffer.Unpooled;
import local.cmi.core.Actor;
import local.cmi.core.CmiData;
import local.cmi.core.DiplomacyProductionTestAccess;
import local.cmi.core.NeutralizationPolicy;
import local.cmi.core.OperationalCore;
import local.cmi.core.Relation;
import local.cmi.core.TargetId;
import local.cmi.client.diplomacy.DiplomacyUiTestAccess;
import local.cmi.diplomacy.network.FtbDiplomacyPayloads;
import local.cmi.diplomacy.network.FtbDiplomacyNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** Deterministic tests for the exact policy/planning functions called in production; no game is started. */
public final class FtbDiplomacyIntegrationRegression {
    private static int assertions;
    private static final UUID OWNER_A = id("10000000-0000-4000-8000-000000000001");
    private static final UUID OWNER_B = id("20000000-0000-4000-8000-000000000002");
    private static final UUID OWNER_C = id("30000000-0000-4000-8000-000000000003");
    private static final UUID OWNER_E = id("50000000-0000-4000-8000-000000000005");
    private static final UUID TEAM_A = id("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID TEAM_B = id("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID TEAM_C = id("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final UUID TEAM_D = id("dddddddd-dddd-4ddd-8ddd-dddddddddddd");
    private static final UUID TEAM_E = id("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee");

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
        check(FtbDiplomacyService.validateRequest(5L, 1) == FtbDiplomacyService.ResultCode.OK &&
                        FtbDiplomacyService.validateRequest(5L, 0) == FtbDiplomacyService.ResultCode.INVALID_REQUEST_ID &&
                        FtbDiplomacyService.validateRequest(5L, FtbDiplomacyPayloads.MAX_REQUEST_ID + 1) ==
                                FtbDiplomacyService.ResultCode.INVALID_REQUEST_ID &&
                        FtbDiplomacyService.validateRequest(0L, 1) == FtbDiplomacyService.ResultCode.INVALID_SESSION,
                "production request gate rejects zero/out-of-range IDs and invalid screen sessions without normalization");
        var preservedRaw = FtbDiplomacyService.updateTargetDeclarations(
                Set.of(TEAM_B.toString(), TEAM_C.toString(), "dddddddd-dddd-4ddd-8ddd-dddddddddddd", "malformed-value"),
                Set.of(TEAM_B.toString(), TEAM_C.toString(), "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee"), TEAM_B,
                new FtbDiplomacyService.Declarations(Set.of(), Set.of()));
        check(preservedRaw.allied().equals(Set.of(TEAM_C.toString(),
                        "dddddddd-dddd-4ddd-8ddd-dddddddddddd", "malformed-value")) &&
                        preservedRaw.hostile().equals(Set.of(TEAM_C.toString(), "eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee")),
                "editing one relation removes only its canonical target entries and preserves valid, deleted, and malformed other values");
        var validBesideDeleted = FtbDiplomacyProperties.normalize(
                Set.of(TEAM_B.toString(), "dddddddd-dddd-4ddd-8ddd-dddddddddddd", "malformed-value"),
                Set.of(), TEAM_A, Set.of(TEAM_A, TEAM_B));
        check(validBesideDeleted.allied().equals(Set.of(TEAM_B)),
                "a deleted/malformed reference in the same stored set does not block another faction's valid state");
        check(FtbDiplomacyService.diplomacyTeamCandidate(true, false, true, false, false) &&
                        FtbDiplomacyService.diplomacyTeamCandidate(true, false, false, true, true) &&
                        !FtbDiplomacyService.diplomacyTeamCandidate(true, false, false, true, false) &&
                        !FtbDiplomacyService.diplomacyTeamCandidate(true, true, true, false, false) &&
                        !FtbDiplomacyService.diplomacyTeamCandidate(false, false, true, false, false),
                "only valid parties and currently effective independent player teams are eligible targets");
        Team visibleParty = teamProxy(TEAM_A, true, false, true, false, OWNER_A);
        Team independentPlayer = teamProxy(TEAM_B, true, false, false, true, OWNER_B);
        Team memberPersonalTeam = teamProxy(TEAM_C, true, false, false, true, OWNER_C);
        Team effectivePartyForMember = teamProxy(TEAM_A, true, false, true, false, OWNER_C);
        Team serverTeam = teamProxy(TEAM_D, true, true, false, false, null);
        Team invalidParty = teamProxy(TEAM_E, false, false, true, false, OWNER_E);
        TeamManager fakeManager = managerProxy(Map.of(TEAM_A, visibleParty, TEAM_B, independentPlayer,
                        TEAM_C, memberPersonalTeam, TEAM_D, serverTeam, TEAM_E, invalidParty),
                Map.of(OWNER_A, visibleParty, OWNER_B, independentPlayer, OWNER_C, effectivePartyForMember,
                        OWNER_E, invalidParty));
        Set<UUID> managerTeams = Set.of(TEAM_A, TEAM_B, TEAM_C, TEAM_D, TEAM_E);
        check(FtbDiplomacyService.isDiplomacyTeam(visibleParty, fakeManager, managerTeams) &&
                        FtbDiplomacyService.isDiplomacyTeam(independentPlayer, fakeManager, managerTeams) &&
                        !FtbDiplomacyService.isDiplomacyTeam(memberPersonalTeam, fakeManager, managerTeams) &&
                        !FtbDiplomacyService.isDiplomacyTeam(serverTeam, fakeManager, managerTeams) &&
                        !FtbDiplomacyService.isDiplomacyTeam(invalidParty, fakeManager, managerTeams),
                "production team predicate includes active parties and independent players, excludes inactive personal and admin teams");

        var snapshotRequest = new FtbDiplomacyPayloads.SnapshotRequest(17L, TEAM_A, 91, true);
        var changeRequest = new FtbDiplomacyPayloads.ChangeRequest(17L, TEAM_A, TEAM_B,
                FtbDiplomacyService.Operation.REQUEST_ALLIANCE, false, false, false, false, 92, null, null);
        var policyRequest = new FtbDiplomacyPayloads.ChangeRequest(17L, TEAM_A, TEAM_A,
                FtbDiplomacyService.Operation.SET_TERRITORIAL_POLICY, false, false, false, false, 93,
                FtbDiplomacyProperties.TerritorialPolicy.WARNING,
                FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE);
        var entry = new FtbDiplomacyPayloads.TeamEntry(TEAM_B, "Bravo", Relation.FRIEND,
                true, false, false, false, false);
        var snapshotResponse = new FtbDiplomacyPayloads.SnapshotResponse(17L, 91, TEAM_A,
                FtbDiplomacyService.ResultCode.OK, true, "Alpha",
                FtbDiplomacyProperties.TerritorialPolicy.WARNING, java.util.List.of(entry));
        var changeResult = new FtbDiplomacyPayloads.ChangeResult(17L, 92,
                FtbDiplomacyService.ResultCode.OK, TEAM_A);
        check(snapshotRequest.equals(roundTrip(FtbDiplomacyPayloads.SnapshotRequest.CODEC, snapshotRequest)) &&
                        changeRequest.equals(roundTrip(FtbDiplomacyPayloads.ChangeRequest.CODEC, changeRequest)) &&
                        policyRequest.equals(roundTrip(FtbDiplomacyPayloads.ChangeRequest.CODEC, policyRequest)) &&
                        snapshotResponse.equals(roundTrip(FtbDiplomacyPayloads.SnapshotResponse.CODEC, snapshotResponse)) &&
                        changeResult.equals(roundTrip(FtbDiplomacyPayloads.ChangeResult.CODEC, changeResult)),
                "all four payload codecs encode and decode session, request, team, operation, and snapshot data");
        check(roundTrip(FtbDiplomacyPayloads.SnapshotResponse.CODEC, snapshotResponse).territorialPolicy() ==
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING &&
                        roundTrip(FtbDiplomacyPayloads.ChangeRequest.CODEC, policyRequest).requestedTerritorialPolicy() ==
                                FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE,
                "snapshot and authenticated change payloads preserve the team territorial policy");
        var invalidIdRequest = new FtbDiplomacyPayloads.ChangeRequest(17L, TEAM_A, TEAM_B,
                FtbDiplomacyService.Operation.SET_NEUTRAL, false, false, false, false,
                FtbDiplomacyPayloads.MAX_REQUEST_ID + 1, null, null);
        var decodedInvalidId = roundTrip(FtbDiplomacyPayloads.ChangeRequest.CODEC, invalidIdRequest);
        check(decodedInvalidId.requestId() == FtbDiplomacyPayloads.MAX_REQUEST_ID + 1 &&
                        FtbDiplomacyService.validateRequest(decodedInvalidId.sessionId(), decodedInvalidId.requestId()) ==
                                FtbDiplomacyService.ResultCode.INVALID_REQUEST_ID,
                "codec preserves an invalid request ID exactly and production rejects it without coercion");

        check(DiplomacyUiTestAccess.acceptsSnapshot(17L, TEAM_A, 91, snapshotResponse) &&
                        !DiplomacyUiTestAccess.acceptsSnapshot(18L, TEAM_A, 91, snapshotResponse) &&
                        !DiplomacyUiTestAccess.acceptsSnapshot(17L, TEAM_C, 91, snapshotResponse) &&
                        !DiplomacyUiTestAccess.acceptsSnapshot(17L, TEAM_A, 90, snapshotResponse),
                "snapshot responses are correlated with the active screen session, opened team, and request");
        check(!DiplomacyUiTestAccess.acceptsSnapshot(17L, TEAM_A, 92, snapshotResponse),
                "a delayed change snapshot cannot replace a newer refresh; completion triggers a fresh correlated request");
        check(DiplomacyUiTestAccess.acceptsChange(17L, TEAM_A, 92, changeResult) &&
                        !DiplomacyUiTestAccess.acceptsChange(18L, TEAM_A, 92, changeResult) &&
                        !DiplomacyUiTestAccess.acceptsChange(17L, TEAM_C, 92, changeResult) &&
                        !DiplomacyUiTestAccess.acceptsChange(17L, TEAM_A, 93, changeResult),
                "change results from stale sessions, different teams, or other requests are ignored");
        check(DiplomacyUiTestAccess.canStartChange(0) && !DiplomacyUiTestAccess.canStartChange(92),
                "a second edit cannot start while one operation is pending");
        check(DiplomacyUiTestAccess.refreshDue(100, false) && !DiplomacyUiTestAccess.refreshDue(99, false) &&
                        !DiplomacyUiTestAccess.refreshDue(100, true) && DiplomacyUiTestAccess.requestTimedOut(200) &&
                        !DiplomacyUiTestAccess.requestTimedOut(199),
                "screen refresh runs every 100 ticks only when open/idle and pending edits have a timeout recovery gate");
        check(DiplomacyUiTestAccess.pageForIndex(7, 3) == 2 && DiplomacyUiTestAccess.pageForIndex(-1, 3) == 0,
                "the preserved selection is mapped to the page that visibly contains it");
        check("cmi.diplomacy.status.ally".equals(DiplomacyUiTestAccess.relationKey(Relation.FRIEND)) &&
                        "cmi.diplomacy.request.outgoing".equals(DiplomacyUiTestAccess.requestKey(entry)),
                "native FRIEND remains visible independently from an outgoing alliance request");
        check("cmi.diplomacy.request.incoming".equals(DiplomacyUiTestAccess.requestKey(
                        new FtbDiplomacyPayloads.TeamEntry(TEAM_B, "Bravo", Relation.FRIEND,
                                false, false, true, false, false))) &&
                        "cmi.diplomacy.request.reciprocal".equals(DiplomacyUiTestAccess.requestKey(
                                new FtbDiplomacyPayloads.TeamEntry(TEAM_B, "Bravo", Relation.FRIEND,
                                        true, false, true, false, false))),
                "incoming and reciprocal alliance requests remain separately visible from effective relation");
        for (int[] size : new int[][]{{220, 160}, {320, 240}, {640, 360}, {1280, 720}}) {
            assertLayout(size[0], size[1]);
        }

        String commonNetwork = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/network/FtbDiplomacyNetwork.java"));
        String clientHandler = Files.readString(Path.of("src/main/java/local/cmi/client/diplomacy/FtbDiplomacyClient.java"));
        String commonDispatch = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/network/FtbDiplomacyClientDispatch.java"));
        check("4".equals(FtbDiplomacyNetwork.PROTOCOL_VERSION) &&
                        commonNetwork.contains("event.registrar(PROTOCOL_VERSION)") && count(commonNetwork, "playToServer(") == 3 &&
                        count(commonNetwork, "playToClient(") == 3 && !clientHandler.contains("RegisterPayloadHandlersEvent"),
                "the common registrar owns exactly three C2S and three S2C payload registrations under protocol 4; client adds none");
        check(!commonNetwork.contains("local.cmi.client") && !commonNetwork.contains("net.minecraft.client") &&
                        !commonDispatch.contains("local.cmi.client") && !commonDispatch.contains("net.minecraft.client"),
                "common payload registration and dispatch have no direct graphical/client class dependency");

        var contradiction = FtbDiplomacyAdapter.resolveSnapshots(OWNER_A, OWNER_B, true, false,
                team(TEAM_A, Set.of(TEAM_B), Set.of(), false), team(TEAM_B, Set.of(), Set.of(TEAM_A), false),
                Set.of(TEAM_A, TEAM_B));
        check(contradiction == Relation.NEUTRAL,
                "contradictory cross-team alliance and hostility declarations remain neutral");
        check(DiplomacyProductionTestAccess.resolveKnownOwnerRelation(OWNER_A, OWNER_B, true, Relation.ENEMY) == Relation.FRIEND,
                "native Better Targeting allied IFF takes precedence over diplomacy");
        check(DiplomacyProductionTestAccess.resolveKnownOwnerRelation(OWNER_A, OWNER_B, false, Relation.NEUTRAL) == Relation.NEUTRAL,
                "Better Targeting ENEMY or absence of an ally signal does not create CMI hostility");

        String legacyHostility = OWNER_A + ":" + OWNER_B;
        ListTag oldEnemies = new ListTag();
        oldEnemies.add(StringTag.valueOf(legacyHostility));
        CompoundTag oldWorldData = new CompoundTag();
        oldWorldData.put("enemies", oldEnemies);
        CmiData legacy = CmiData.load(oldWorldData, null);
        CompoundTag preservedWorldData = legacy.save(new CompoundTag(), null);
        check(preservedWorldData.getList("enemies", Tag.TAG_STRING).size() == 1 &&
                        legacyHostility.equals(preservedWorldData.getList("enemies", Tag.TAG_STRING).getString(0)),
                "legacy hostility strings remain byte-for-byte represented in their original NBT list");
        check(DiplomacyProductionTestAccess.resolveKnownOwnerRelation(OWNER_A, OWNER_B, false, Relation.NEUTRAL) == Relation.NEUTRAL,
                "preserved hostile NBT cannot restore active diplomacy authority");
        check(java.util.Arrays.stream(CmiData.class.getDeclaredMethods()).noneMatch(method ->
                        method.getName().equals("enemy") || method.getName().equals("hostile")),
                "CmiData no longer exposes operational legacy diplomacy methods");

        CompoundTag shot = new CompoundTag();
        shot.putUUID("cmiOwner", OWNER_A);
        shot.putString("cmiIff", "KX-ALPHA");
        Actor preservedShot = DiplomacyProductionTestAccess.projectileActor(shot, () -> new Actor(OWNER_B, "", null));
        check(OWNER_A.equals(preservedShot.owner()) && "KX-ALPHA".equals(preservedShot.iff()),
                "projectile historical author remains independent of later diplomacy changes");
        check(!NeutralizationPolicy.allows("projectexplosive:unlisted_future_bomb", true) &&
                        !NeutralizationPolicy.allows("projectexplosive:small_bomb", true),
                "diplomacy integration does not grant new neutralization permissions");
        check(combatDecision(Relation.ENEMY, false).combatAuthorized(),
                "unprotected one-way hostile contacts use the common production combat gate");
        check(!combatDecision(Relation.ENEMY, true).combatAuthorized(),
                "independent protection blocks an otherwise hostile engagement");
        check(!combatDecision(Relation.FRIEND, false).combatAuthorized(),
                "accredited allies remain denied by the common production combat gate");

        check(FtbDiplomacyService.Operation.fromWire(99) == null,
                "unknown wire operation IDs are rejected");
        check(FtbDiplomacyService.MAX_VISIBLE_TEAMS == 256,
                "server response team list has a strict bounded size");
        String modBootstrap = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        check(!modBootstrap.contains("RegisterCommandsEvent") && !modBootstrap.contains("Commands.literal(") &&
                        !modBootstrap.contains("CommandDispatcher<") && !modBootstrap.contains("dispatcher.register("),
                "the production mod bootstrap registers no legacy or replacement CMI command");
        String adapterSource = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java"));
        check(adapterSource.contains("getTeamForPlayerID(owner)") && !adapterSource.contains("getPlayerTeamForPlayerID") &&
                        adapterSource.contains("assessPair") && adapterSource.contains("getTeamByID"),
                "production resolves effective FTB teams and uses direct current-team lookups for combat pairs");
        check(Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyService.java")).contains("manager.getTeams()"),
                "the bulk diplomacy snapshot still takes one team-list snapshot");
        String serviceSource = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyService.java"));
        check(serviceSource.contains("syncOnePropertyToTeam(FtbDiplomacyProperties.ALLIED_TEAMS") &&
                        serviceSource.contains("syncOnePropertyToTeam(FtbDiplomacyProperties.HOSTILE_TEAMS"),
                "property changes use FTB's explicit team synchronization APIs");
        check(serviceSource.contains("getProperty(FtbDiplomacyProperties.ALLIED_TEAMS)") &&
                        serviceSource.contains("getProperty(FtbDiplomacyProperties.HOSTILE_TEAMS)"),
                "service reads and changes only the two registered FTB diplomatic properties");

        System.out.println("FTB diplomacy integration regression passed: " + assertions + " deterministic assertions");
    }

    private static OperationalCore.Decision combatDecision(Relation relation, boolean independentProtection) {
        return OperationalCore.evaluate(new OperationalCore.Evidence(
                new TargetId(TargetId.Kind.ENTITY, OWNER_B), true,
                new OperationalCore.Identity(OWNER_A, null, true),
                new OperationalCore.Identity(OWNER_B, null, true),
                new OperationalCore.Diplomacy(true, relation, relation == Relation.ENEMY,
                        false, false, false),
                new OperationalCore.Territory(true, false, false,
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING, false),
                new OperationalCore.Protection(independentProtection, false, false, false), false));
    }

    private static FtbDiplomacyAdapter.TeamSnapshot team(UUID id, Set<UUID> allies, Set<UUID> hostile, boolean nativeAlly) {
        return new FtbDiplomacyAdapter.TeamSnapshot(id, true, allies, hostile, Set.of(), nativeAlly);
    }

    private static Team teamProxy(UUID id, boolean valid, boolean server, boolean party,
                                  boolean player, UUID owner) {
        return (Team) Proxy.newProxyInstance(Team.class.getClassLoader(), new Class<?>[]{Team.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getId" -> id;
                    case "isValid" -> valid;
                    case "isServerTeam" -> server;
                    case "isPartyTeam" -> party;
                    case "isPlayerTeam" -> player;
                    case "getOwner" -> owner;
                    case "toString" -> "TestTeam[" + id + "]";
                    case "hashCode" -> id.hashCode();
                    case "equals" -> proxy == (args == null ? null : args[0]);
                    default -> defaultValue(method.getReturnType());
                });
    }

    private static TeamManager managerProxy(Map<UUID, Team> teams, Map<UUID, Team> effectiveTeams) {
        return (TeamManager) Proxy.newProxyInstance(TeamManager.class.getClassLoader(),
                new Class<?>[]{TeamManager.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getTeamForPlayerID" -> Optional.ofNullable(effectiveTeams.get((UUID) args[0]));
                    case "getTeamByID" -> Optional.ofNullable(teams.get((UUID) args[0]));
                    case "toString" -> "TestTeamManager";
                    default -> defaultValue(method.getReturnType());
                });
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        return null;
    }

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            codec.encode(buffer, value);
            return codec.decode(buffer);
        } finally {
            buffer.release();
        }
    }

    private static void assertLayout(int width, int height) {
        int[] layout = DiplomacyUiTestAccess.layout(width, height);
        boolean compact = layout[0] == 1;
        int listTop = layout[1], rowHeight = layout[2], rowStep = layout[3], rows = layout[4];
        int detailsY = layout[5], actionY = layout[6], resultY = layout[7], resultHeight = layout[8];
        int navY = layout[9], navHeight = layout[10];
        int detailHeight = (compact ? 3 * 12 + 2 : 4 * 16 + 6);
        int actionHeight = compact ? 18 : 20;
        int availableList = Math.max(0, detailsY - 3 - listTop);
        int listEnd = rows == 0 ? listTop : listTop + (rows - 1) * rowStep + rowHeight;
        check(rows >= 0 && listTop >= 0 && detailsY >= listTop && listEnd <= listTop + availableList &&
                        detailsY + detailHeight <= actionY - 3 && actionY + actionHeight <= resultY - 3 &&
                        resultY + resultHeight <= navY - 2 && navY + navHeight <= height - 3,
                "responsive diplomacy layout stays ordered and inside " + width + "x" + height);
    }

    private static int count(String input, String token) {
        int count = 0;
        int from = 0;
        while ((from = input.indexOf(token, from)) >= 0) { count++; from += token.length(); }
        return count;
    }

    private static UUID id(String value) { return UUID.fromString(value); }

    private static void check(boolean value, String label) {
        assertions++;
        if (!value) throw new AssertionError(label);
    }
}
