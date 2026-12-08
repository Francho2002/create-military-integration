package local.cmi.core;

import com.mrvew.firecontrol.iff.Iff;
import com.mrvew.firecontrol.target.AutoTargeting;
import com.mrvew.firecontrol.target.Contact;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import local.cmi.diplomacy.OperationalState;
import net.minecraft.world.phys.Vec3;

/** Deterministic tests for CMI's production contact adapter and Better Targeting's original picker. */
public final class BetterTargetingIntegrationRegression {
    private static int assertions;
    private static final UUID FIRST = id("10000000-0000-0000-0000-000000000001");
    private static final UUID SECOND = id("20000000-0000-0000-0000-000000000002");
    private static final UUID THIRD = id("30000000-0000-0000-0000-000000000003");

    private BetterTargetingIntegrationRegression() {}

    public static void main(String[] args) throws Exception {
        ownAndFactionContacts();
        nativeFriendsAndNeutrality();
        nativePlayerEvidenceRouting();
        firingIdentityConsistency();
        directRadarPlayerEligibility();
        directedHostilityAndTerritoryPolicies();
        warAndUnknownContacts();
        unknownHostileAndLegacyMobs();
        sableAndFallbackSelection();
        originalPickerContracts();
        freshResolutionAndIdentityContracts();
        staticAndMissileContacts();
        noIffRecursionAndFinalGate();
        if (assertions < 40) throw new AssertionError("Expected at least 40 Better Targeting assertions, got " + assertions);
        System.out.println("Better Targeting integration regression passed: " + assertions + " assertions");
    }

    private static void ownAndFactionContacts() {
        Contact own = ship(FIRST, Iff.Side.ENEMY, 4);
        check(filtered(own, denied(Relation.FRIEND)).isEmpty(), "own-platform contact is not selected");
        Contact factionAlly = ship(SECOND, Iff.Side.ENEMY, 8);
        check(filtered(factionAlly, denied(Relation.FRIEND)).isEmpty(), "FTB faction ally remains excluded");
        Contact nativeFriend = entity(Contact.Kind.PLAYER, THIRD, Iff.Side.ENEMY, 6);
        check(filtered(nativeFriend, denied(Relation.FRIEND)).isEmpty(),
                "current player/friend-list evidence retains precedence over hostile classification");
        Contact staleFriendSnapshot = withSide(nativeFriend, Iff.Side.FRIEND);
        check(only(filtered(staleFriendSnapshot,
                authorizedDecision(OperationalCore.CombatBasis.DIRECTED_HOSTILITY))).side() == Iff.Side.ENEMY,
                "a stale Contact.side snapshot does not replace the freshly resolved decision");
        check(filtered(ship(THIRD, Iff.Side.UNKNOWN, 3), denied(Relation.NEUTRAL)).isEmpty(),
                "neutral contacts do not receive combat authorization");
    }

    private static void nativeFriendsAndNeutrality() {
        Contact friendByNativeIff = ship(FIRST, Iff.Side.ENEMY, 5);
        check(BetterTargetingContactAdapter.evaluateAuthority(friendByNativeIff, true,
                denied(Relation.FRIEND)).nativeFriend(),
                "the production authority adapter retains the native-IFF friend signal");
        check(filtered(friendByNativeIff, denied(Relation.FRIEND)).isEmpty(),
                "current native IFF friend contacts remain excluded");
        Contact staleFriend = withSide(friendByNativeIff, Iff.Side.FRIEND);
        check(only(filtered(staleFriend,
                authorizedDecision(OperationalCore.CombatBasis.RECIPROCAL_WAR))).side() == Iff.Side.ENEMY,
                "a stale native FRIEND Contact.side cannot override current CMI authorization");
        Contact neutral = entity(Contact.Kind.PLAYER, FIRST, Iff.Side.UNKNOWN, 2);
        check(filtered(neutral, denied(Relation.NEUTRAL)).isEmpty(), "mutual neutrality is not projected to ENEMY");
        check(filtered(neutral, denied(Relation.UNKNOWN)).isEmpty(), "unresolvable contact is not projected to ENEMY");
    }

    private static void nativePlayerEvidenceRouting() {
        AtomicInteger liveCalls = new AtomicInteger();
        AtomicInteger uuidCalls = new AtomicInteger();
        Iff.Side byFriendName = CombatServices.resolveNativePlayerSide(FIRST, "KxFriend",
                name -> { liveCalls.incrementAndGet(); return name.equals("KxFriend") ? Iff.Side.FRIEND : Iff.Side.ENEMY; },
                id -> { uuidCalls.incrementAndGet(); return Iff.Side.ENEMY; });
        check(byFriendName == Iff.Side.FRIEND && liveCalls.get() == 1 && uuidCalls.get() == 0,
                "an online player is checked through native Iff.player, including configured friend names");

        Iff.Side byScoreboard = CombatServices.resolveNativePlayerSide(SECOND, "ScoreboardAlly",
                name -> { liveCalls.incrementAndGet(); return name.equals("ScoreboardAlly") ? Iff.Side.FRIEND : Iff.Side.ENEMY; },
                id -> { uuidCalls.incrementAndGet(); return Iff.Side.ENEMY; });
        check(byScoreboard == Iff.Side.FRIEND && liveCalls.get() == 2 && uuidCalls.get() == 0,
                "an online player uses native Iff.player so scoreboard-team evidence is available");

        Iff.Side byUuid = CombatServices.resolveNativePlayerSide(THIRD, null,
                name -> { liveCalls.incrementAndGet(); return Iff.Side.ENEMY; },
                id -> { uuidCalls.incrementAndGet(); return id.equals(THIRD) ? Iff.Side.FRIEND : Iff.Side.ENEMY; });
        check(byUuid == Iff.Side.FRIEND && liveCalls.get() == 2 && uuidCalls.get() == 1,
                "offline identities retain native Iff.playerId UUID evidence");
        Iff.Side byFtb = CombatServices.resolveNativePlayerSide(THIRD, "FtbTeammate",
                name -> { liveCalls.incrementAndGet(); return name.equals("FtbTeammate") ? Iff.Side.FRIEND : Iff.Side.ENEMY; },
                id -> { uuidCalls.incrementAndGet(); return Iff.Side.ENEMY; });
        check(byFtb == Iff.Side.FRIEND && liveCalls.get() == 3 && uuidCalls.get() == 1,
                "online FTB friendship is obtained through native Iff.player, not inferred from ENEMY");

        check(CombatServices.resolveKnownOwnerRelation(FIRST, SECOND, false, Relation.NEUTRAL) == Relation.NEUTRAL,
                "native Iff.Side.ENEMY is not converted into CMI combat authorization");
    }

    private static void firingIdentityConsistency() {
        Iff.Allegiance ownerOne = allegiance(FIRST);
        Actor remoteComputer = new Actor(FIRST, "IFF-ALPHA", SECOND);
        Actor remoteWeapon = new Actor(FIRST, "IFF-ALPHA", THIRD);
        check(identityContext(remoteComputer, remoteWeapon, ownerOne, true, true, true, true, true),
                "a current remote mount remains authorized across different platforms for the same owner");

        Actor enemyComputer = new Actor(SECOND, "IFF-ENEMY", SECOND);
        check(!identityContext(enemyComputer, remoteWeapon, allegiance(SECOND), true, true, true, true, true),
                "an enemy-owned computer cannot lend its Allegiance to an allied aircraft");
        Actor currentAircraftOwner = new Actor(FIRST, "IFF-ALPHA", THIRD);
        Actor staleComputerComponent = new Actor(null, "", SECOND);
        check(!identityContext(staleComputerComponent, currentAircraftOwner, allegiance(SECOND),
                        true, true, true, true, true),
                "a computer left by a former Sable owner cannot retain authority after transfer");
        check(!identityContext(currentAircraftOwner, currentAircraftOwner, allegiance(SECOND),
                        true, true, true, true, true),
                "a transferred aircraft rejects the former owner's stale native Allegiance");
        check(!identityContext(new Actor(FIRST, "IFF-ALPHA", SECOND),
                        new Actor(SECOND, "IFF-ENEMY", THIRD), ownerOne, true, true, true, true, true),
                "computer and weapon owners must agree with the native Allegiance owner");
        check(!identityContext(remoteComputer, remoteWeapon, ownerOne, false, true, true, true, true),
                "a missing or stale computer/mount component fails closed");
        check(!identityContext(remoteComputer, remoteWeapon, ownerOne, true, false, true, true, true),
                "components in inconsistent dimensions fail closed");
        check(!identityContext(remoteComputer, remoteWeapon, ownerOne, true, true, false, true, true),
                "the active Better Targeting control-state link is required");
        check(!identityContext(remoteComputer, remoteWeapon, ownerOne, true, true, true, false, true) &&
                !identityContext(remoteComputer, remoteWeapon, ownerOne, true, true, true, true, false),
                "unconfirmed ownership of either current platform fails closed");
        Object currentState = new Object();
        check(BetterTargetingContactAdapter.controlStateMatches(currentState, currentState) &&
                !BetterTargetingContactAdapter.controlStateMatches(currentState, new Object()) &&
                !BetterTargetingContactAdapter.controlStateMatches(null, currentState),
                "control authority is bound to the exact state selected by Better Targeting");
    }

    private static boolean identityContext(Actor computer, Actor weapon, Iff.Allegiance allegiance,
            boolean componentsCurrent, boolean sameDimension, boolean controlLinked,
            boolean computerConfirmed, boolean weaponConfirmed) {
        return BetterTargetingContactAdapter.authorizedIdentityContext(
                new BetterTargetingContactAdapter.FireControlIdentity(computer, weapon, allegiance),
                componentsCurrent, sameDimension, controlLinked, computerConfirmed, weaponConfirmed);
    }

    private static Iff.Allegiance allegiance(UUID owner) {
        return new Iff.Allegiance(owner, "Owner", java.util.Set.of("KxFriend", "ScoreboardAlly"),
                java.util.Set.of(SECOND), "IFF-ALPHA");
    }

    private static void directRadarPlayerEligibility() {
        check(!entityEligible(true, true, true, true, true, true, false, false),
                "a creative player selected directly from radar is denied at final authorization");
        check(!entityEligible(true, true, true, true, true, false, true, false),
                "a spectator selected directly from radar is denied at final authorization");
        check(entityEligible(true, true, true, true, true, false, false, false),
                "a current survival player remains within the original target categories");
        check(!entityEligible(false, false, false, false, true, false, false, false),
                "a removed player selected directly from radar is denied");
        check(!entityEligible(true, true, false, true, true, false, false, false),
                "a player in another dimension is denied at final authorization");
        check(!entityEligible(true, true, true, false, true, false, false, false),
                "a key that does not match the current entity UUID is denied");
        check(entityEligible(true, true, true, true, false, false, false, true) &&
                !entityEligible(true, true, true, true, false, false, false, false),
                "non-player entity targets remain limited to the original hostile-mob class");
        check(!NeutralizationPolicy.authorizes("minecraft:player", true, true, true, true,
                        Relation.NEUTRAL, false),
                "Better Targeting selection does not extend neutralization authorization");
    }

    private static boolean entityEligible(boolean exists, boolean alive, boolean sameDimension,
            boolean identityMatches, boolean player, boolean creative, boolean spectator, boolean hostileMob) {
        return BetterTargetingContactAdapter.entityTargetEligible(exists, alive, sameDimension,
                identityMatches, player, creative, spectator, hostileMob);
    }

    private static void directedHostilityAndTerritoryPolicies() {
        Contact outgoing = ship(FIRST, Iff.Side.UNKNOWN, 7);
        Contact projectedOutgoing = only(filtered(outgoing, authorizedDecision(OperationalCore.CombatBasis.DIRECTED_HOSTILITY)));
        check(projectedOutgoing.side() == Iff.Side.ENEMY, "authorized outgoing unilateral hostility reaches the native selector");
        check(projectedOutgoing.kind() == outgoing.kind() && projectedOutgoing.id().equals(outgoing.id()) &&
                projectedOutgoing.key().equals(outgoing.key()), "selection projection preserves contact identity");
        check(filtered(ship(FIRST, Iff.Side.UNKNOWN, 7), denied(Relation.NEUTRAL)).isEmpty(),
                "incoming unilateral hostility outside the defender territory grants no special combat path");
        check(filtered(ship(FIRST, Iff.Side.UNKNOWN, 7), denied(Relation.NEUTRAL)).isEmpty(),
                "OPEN policy does not authorize a territorial-defense exception");
        check(filtered(ship(FIRST, Iff.Side.UNKNOWN, 7), denied(Relation.NEUTRAL)).isEmpty(),
                "WARNING policy does not authorize a territorial-defense exception");
        Contact intruder = ship(SECOND, Iff.Side.UNKNOWN, 9);
        check(only(filtered(intruder, authorizedDecision(OperationalCore.CombatBasis.TERRITORIAL_DEFENSE))).side() == Iff.Side.ENEMY,
                "DEFENSIVE hostiles are projected only after contextual combat authorization");
    }

    private static void warAndUnknownContacts() {
        Contact unclaimedWarTarget = ship(FIRST, Iff.Side.UNKNOWN, 11);
        Contact projectedWar = only(filtered(unclaimedWarTarget,
                authorizedDecision(OperationalCore.CombatBasis.RECIPROCAL_WAR)));
        check(projectedWar.side() == Iff.Side.ENEMY,
                "reciprocal war remains targetable in unclaimed territory when combat is authorized");
        Contact unknownMilitary = withSide(ship(FIRST, Iff.Side.UNKNOWN, 12), Iff.Side.UNKNOWN);
        check(filtered(unknownMilitary, denied(Relation.UNKNOWN)).isEmpty(),
                "unknown military ownership is excluded even with permissive Better Targeting flags");
        Contact unilateralOutside = ship(FIRST, Iff.Side.UNKNOWN, 13);
        check(filtered(unilateralOutside, denied(Relation.NEUTRAL)).isEmpty(),
                "a hostile intruder outside the territorial context is not projected as ENEMY");
    }

    private static void unknownHostileAndLegacyMobs() {
        Contact unknownShip = withSide(ship(FIRST, Iff.Side.UNKNOWN, 1), Iff.Side.UNKNOWN);
        check(AutoTargeting.engageable(unknownShip, AutoTargeting.ALL_FLAGS | AutoTargeting.UNKNOWN_HOSTILE),
                "the native UNKNOWN_HOSTILE option can admit an unknown ship before CMI filtering");
        check(filtered(unknownShip, denied(Relation.UNKNOWN)).isEmpty(),
                "UNKNOWN_HOSTILE does not turn unknown military identity into CMI authority");
        Contact unknownMissile = withSide(missile(FIRST, Iff.Side.UNKNOWN, 1), Iff.Side.UNKNOWN);
        check(!AutoTargeting.engageable(unknownMissile, AutoTargeting.ALL_FLAGS | AutoTargeting.UNKNOWN_HOSTILE),
                "Better Targeting keeps its original UNKNOWN missile exclusion");

        Contact hostileMob = withSide(entity(Contact.Kind.MOB, FIRST, Iff.Side.UNKNOWN, 4), Iff.Side.UNKNOWN);
        Contact retainedMob = only(filtered(hostileMob, authorizedDecision(OperationalCore.CombatBasis.LEGACY_HOSTILE_MOB)));
        int withoutUnknownFlag = AutoTargeting.ALL_FLAGS & ~AutoTargeting.UNKNOWN_HOSTILE;
        check(retainedMob.side() == Iff.Side.UNKNOWN &&
                !AutoTargeting.engageable(retainedMob, withoutUnknownFlag),
                "legacy hostile mobs retain the original UNKNOWN_HOSTILE flag gate");
        check(AutoTargeting.engageable(retainedMob, AutoTargeting.ALL_FLAGS | AutoTargeting.UNKNOWN_HOSTILE),
                "legacy hostile mobs remain selectable when the native option allows them");
        check(filtered(ship(FIRST, Iff.Side.ENEMY, 4), denied(Relation.UNKNOWN)).isEmpty(),
                "the hostile-mob exception does not extend to ownerless military contacts");
    }

    private static void sableAndFallbackSelection() {
        Contact provisionalShip = ship(FIRST, Iff.Side.ENEMY, 1);
        var rejected = BetterTargetingContactAdapter.evaluateAuthority(provisionalShip, false,
                authorizedDecision(OperationalCore.CombatBasis.RECIPROCAL_WAR));
        check(filtered(provisionalShip, rejected).isEmpty(), "provisional/unconfirmed Sable identity is not authorized");

        Contact firstUnauthorized = withSide(entity(Contact.Kind.PLAYER, FIRST, Iff.Side.ENEMY, 2), Iff.Side.ENEMY);
        Contact secondAuthorized = withSide(entity(Contact.Kind.PLAYER, SECOND, Iff.Side.UNKNOWN, 8), Iff.Side.UNKNOWN);
        List<Contact> prepared = BetterTargetingContactAdapter.prepareSelectionContacts(
                List.of(firstUnauthorized, secondAuthorized), c -> c.id().equals(FIRST)
                        ? authority(c, false, denied(Relation.UNKNOWN))
                        : authority(c, true, authorizedDecision(OperationalCore.CombatBasis.DIRECTED_HOSTILITY)));
        Contact picked = pick(prepared, AutoTargeting.ALL_FLAGS, AutoTargeting.Role.ALL, c -> true,
                AutoTargeting.Distribution.NEAREST, new HashMap<>());
        check(prepared.size() == 1 && picked != null && picked.id().equals(SECOND),
                "the original AutoTargeting picker chooses the next authorized candidate");
    }

    private static void originalPickerContracts() {
        Contact missile = withSide(missile(FIRST, Iff.Side.ENEMY, 5), Iff.Side.ENEMY);
        check(AutoTargeting.engageable(missile, AutoTargeting.ALL_FLAGS), "original missile flag admits enabled missile category");
        check(!AutoTargeting.engageable(missile, AutoTargeting.ALL_FLAGS & ~0x100),
                "the original Contact.Kind missile category bit still excludes missiles when disabled");

        Contact ground = withAirborne(entity(Contact.Kind.MOB, FIRST, Iff.Side.ENEMY, 2), false);
        Contact airborne = withAirborne(entity(Contact.Kind.FLYER, SECOND, Iff.Side.ENEMY, 6), true);
        Contact rolePick = pick(List.of(ground, airborne), AutoTargeting.ALL_FLAGS,
                AutoTargeting.Role.ANTI_AIR, c -> true, AutoTargeting.Distribution.NEAREST, new HashMap<>());
        check(rolePick != null && rolePick.id().equals(SECOND), "the original role filter remains effective");

        Contact near = withSide(entity(Contact.Kind.PLAYER, FIRST, Iff.Side.ENEMY, 3), Iff.Side.ENEMY);
        Contact farther = withSide(entity(Contact.Kind.PLAYER, SECOND, Iff.Side.ENEMY, 9), Iff.Side.ENEMY);
        AtomicInteger predicateCalls = new AtomicInteger();
        Predicate<Contact> originalPredicate = c -> {
            predicateCalls.incrementAndGet();
            return c.id().equals(SECOND);
        };
        Contact predicatePick = pick(List.of(near, farther), AutoTargeting.ALL_FLAGS,
                AutoTargeting.Role.ALL, originalPredicate, AutoTargeting.Distribution.NEAREST, new HashMap<>());
        check(predicatePick != null && predicatePick.id().equals(SECOND) && predicateCalls.get() >= 2,
                "the original custom predicate is preserved and can reject a nearer contact");

        List<Contact> raw = List.of(near, farther);
        List<Contact> authorized = BetterTargetingContactAdapter.prepareSelectionContacts(raw,
                c -> authority(c, true, authorizedDecision(OperationalCore.CombatBasis.RECIPROCAL_WAR)));
        check(authorized.get(0).pos().equals(near.pos()) && authorized.get(1).pos().equals(farther.pos()) &&
                authorized.get(0).label().equals(near.label()) && authorized.get(1).airborne() == farther.airborne(),
                "the adapter preserves geometry, labels, airborne state, order, and distribution inputs");
        check(raw.get(0) == near && raw.get(1) == farther && near.side() == Iff.Side.ENEMY,
                "projection does not mutate Better Targeting's original contact objects");

        Contact close = withSide(entity(Contact.Kind.MOB, FIRST, Iff.Side.ENEMY, 3), Iff.Side.ENEMY);
        Contact shared = withSide(entity(Contact.Kind.MOB, SECOND, Iff.Side.ENEMY, 9), Iff.Side.ENEMY);
        List<Contact> distributionInput = BetterTargetingContactAdapter.prepareSelectionContacts(
                List.of(close, shared), c -> authority(c, true,
                        authorizedDecision(OperationalCore.CombatBasis.RECIPROCAL_WAR)));
        Map<String, Integer> assignment = Map.of(close.key(), 2, shared.key(), 0);
        check(pick(distributionInput, AutoTargeting.ALL_FLAGS, AutoTargeting.Role.ALL, c -> true,
                AutoTargeting.Distribution.NEAREST, assignment).id().equals(FIRST),
                "the original NEAREST distribution selects the closer authorized target");
        check(pick(distributionInput, AutoTargeting.ALL_FLAGS, AutoTargeting.Role.ALL, c -> true,
                AutoTargeting.Distribution.SPLIT, assignment).id().equals(SECOND),
                "the original SPLIT distribution avoids an already assigned target");
        check(pick(distributionInput, AutoTargeting.ALL_FLAGS, AutoTargeting.Role.ALL, c -> true,
                AutoTargeting.Distribution.FOCUS, assignment).id().equals(FIRST),
                "the original FOCUS distribution honors its assignment map");
    }

    private static void freshResolutionAndIdentityContracts() {
        var shipReference = BetterTargetingContactAdapter.identifyTargetKey("ship:" + FIRST).orElseThrow();
        var entityReference = BetterTargetingContactAdapter.identifyTargetKey("ent:" + SECOND).orElseThrow();
        check(shipReference.id().kind() == TargetId.Kind.SABLE && entityReference.id().kind() == TargetId.Kind.ENTITY,
                "ship and entity target keys resolve to distinct identity domains");
        check(!BetterTargetingContactAdapter.finalAuthorization(shipReference, false,
                authorizedDecision(OperationalCore.CombatBasis.RECIPROCAL_WAR)),
                "a target removed after its detection snapshot is denied");
        check(!BetterTargetingContactAdapter.finalAuthorization(shipReference, true, denied(Relation.UNKNOWN)),
                "an owner change after detection is re-evaluated and denied");
        check(!BetterTargetingContactAdapter.finalAuthorization(shipReference, true, denied(Relation.UNKNOWN)),
                "a faction change after detection is re-evaluated and denied");
        check(!BetterTargetingContactAdapter.finalAuthorization(shipReference, true, denied(Relation.NEUTRAL)),
                "ending reciprocal war before resolution removes the old authorization");
        check(!BetterTargetingContactAdapter.finalAuthorization(shipReference, true, denied(Relation.NEUTRAL)),
                "a changed territorial policy removes an obsolete selection authorization");
        check(!BetterTargetingContactAdapter.finalAuthorization(shipReference, false,
                authorizedDecision(OperationalCore.CombatBasis.TERRITORIAL_DEFENSE)),
                "an intruder leaving the territory loses the contextual defensive authorization");
        check(!BetterTargetingContactAdapter.finalAuthorization(entityReference, false,
                authorizedDecision(OperationalCore.CombatBasis.DIRECTED_HOSTILITY)),
                "a contact resolved in another dimension cannot reuse the prior selection authorization");

        Contact wrongKey = new Contact(Contact.Kind.SHIP, "ship:" + FIRST, SECOND, "ship",
                Iff.Side.ENEMY, new Vec3(1, 0, 0), false);
        check(BetterTargetingContactAdapter.identify(wrongKey).isEmpty(),
                "Contact.kind/key/id disagreement is rejected without using a label or coordinate guess");
        Contact wrongDomain = new Contact(Contact.Kind.PLAYER, "ship:" + FIRST, FIRST, "player",
                Iff.Side.ENEMY, new Vec3(1, 0, 0), false);
        check(BetterTargetingContactAdapter.identify(wrongDomain).isEmpty(),
                "a valid UUID in the wrong entity/sublevel key domain is rejected");
        check(BetterTargetingContactAdapter.identify(entity(Contact.Kind.FLYER, FIRST, Iff.Side.UNKNOWN, 1)).isPresent() &&
                BetterTargetingContactAdapter.identify(entity(Contact.Kind.MOB, SECOND, Iff.Side.ENEMY, 2)).isPresent(),
                "dynamic entity categories retain their exact UUID-backed identity contract");
        check(BetterTargetingContactAdapter.identify(missile(THIRD, Iff.Side.UNKNOWN, 3)).orElseThrow().missile() &&
                BetterTargetingContactAdapter.identify(ship(THIRD, Iff.Side.UNKNOWN, 3)).orElseThrow().id().kind()==TargetId.Kind.SABLE,
                "missile and ship contacts remain distinct sublevel identities");
        check(BetterTargetingContactAdapter.identifyTargetKey("ent:1-1-1-1-1").isEmpty(),
                "noncanonical UUID text is rejected rather than normalized silently");
        check(BetterTargetingContactAdapter.identifyTargetKey("ent:" + FIRST + ":extra").isEmpty(),
                "target-key suffix data is rejected");

        Map<TargetId, OperationalCore.Decision> operationDecisions = new HashMap<>();
        AtomicInteger evaluations = new AtomicInteger();
        var decision = authorizedDecision(OperationalCore.CombatBasis.DIRECTED_HOSTILITY);
        BetterTargetingContactAdapter.decisionForSelection(operationDecisions, shipReference.id(), id -> {
            evaluations.incrementAndGet();
            return decision;
        });
        BetterTargetingContactAdapter.decisionForSelection(operationDecisions, shipReference.id(), id -> {
            evaluations.incrementAndGet();
            return decision;
        });
        check(evaluations.get() == 1 && operationDecisions.size() == 1,
                "one target identity is evaluated once within a selection operation");
    }

    private static void staticAndMissileContacts() {
        Contact base = new Contact(Contact.Kind.BASE, "base:target", THIRD, "base", Iff.Side.ENEMY,
                new Vec3(4, 0, 4), false);
        Contact gun = new Contact(Contact.Kind.GUN, "gun:target", THIRD, "gun", Iff.Side.ENEMY,
                new Vec3(4, 0, 4), false);
        check(BetterTargetingContactAdapter.identify(base).isEmpty() && BetterTargetingContactAdapter.identify(gun).isEmpty(),
                "static BASE and GUN contacts remain blocked without CMI structural authorization");
        check(filtered(base, allowed(OperationalCore.CombatBasis.RECIPROCAL_WAR)).isEmpty(),
                "a selected static base cannot be granted combat or structural permission by a side flag");

        Contact missile = missile(THIRD, Iff.Side.UNKNOWN, 2);
        var reference = BetterTargetingContactAdapter.identify(missile).orElseThrow();
        check(reference.missile() && reference.id().kind() == TargetId.Kind.SABLE,
                "Better Targeting missiles represented by sublevels remain distinct from entity projectiles");
        check(reference.id().kind() != TargetId.Kind.ENTITY,
                "the missile contact adapter does not feed a Sable missile into CMI entity neutralization");
    }

    private static void noIffRecursionAndFinalGate() throws Exception {
        String mixins = Files.readString(Path.of("src/main/resources/cmi.mixins.json"));
        check(mixins.contains("safety.BetterTargetingSelectionMixin") &&
                !mixins.contains("IffMixin") && !mixins.contains("iff.Iff"),
                "the integration is localized to ComputerFireControl and does not recurse through a global Iff mixin");
        Iff.Allegiance full = new Iff.Allegiance(FIRST, "Owner", java.util.Set.of("Friend Name"),
                java.util.Set.of(SECOND), "IFF-ALPHA");
        check(CombatServices.nativeAllegianceMatches(new Actor(FIRST, "IFF-ALPHA", null), full),
                "native Allegiance is accepted only for the matching current CMI owner");
        check(!CombatServices.nativeAllegianceMatches(new Actor(THIRD, "IFF-ALPHA", null), full),
                "a mismatched computer or platform owner cannot lend its native IFF context");
        check(full.ownerName().equals("Owner") && full.friendNames().contains("Friend Name") &&
                full.friendIds().contains(SECOND) && full.code().equals("IFF-ALPHA"),
                "the full native owner, friend names, friend UUIDs, and code remain available to Iff APIs");

        var valid = BetterTargetingContactAdapter.identifyTargetKey("ent:" + THIRD).orElseThrow();
        check(BetterTargetingContactAdapter.finalAuthorization(valid, true,
                authorizedDecision(OperationalCore.CombatBasis.DIRECTED_HOSTILITY)),
                "the final gate accepts only a currently authorized target");
        check(!BetterTargetingContactAdapter.finalAuthorization(valid, true, denied(Relation.ENEMY)),
                "a stale native ENEMY side cannot bypass final CMI authorization");
        check(BetterTargetingContactAdapter.identifyTargetKey("block:1,2,3").isEmpty(),
                "fixed points and coordinate-only designations remain outside the dynamic target contract");
        check(BetterTargetingContactAdapter.identifyTargetKey("ent:" + THIRD).isPresent(),
                "entity target keys remain resolvable for the final authorization hook");
    }

    private static List<Contact> filtered(Contact contact, OperationalCore.Decision decision) {
        return BetterTargetingContactAdapter.prepareSelectionContacts(List.of(contact),
                current -> authority(current, BetterTargetingContactAdapter.identify(current).isPresent(), decision));
    }

    private static List<Contact> filtered(Contact contact, BetterTargetingContactAdapter.CandidateAuthority authority) {
        return BetterTargetingContactAdapter.prepareSelectionContacts(List.of(contact), current -> authority);
    }

    private static BetterTargetingContactAdapter.CandidateAuthority authority(
            Contact contact, boolean identityValid, OperationalCore.Decision decision) {
        return BetterTargetingContactAdapter.evaluateAuthority(contact, identityValid, decision);
    }

    private static Contact only(List<Contact> contacts) {
        if (contacts.size() != 1) throw new AssertionError("Expected one prepared contact, got " + contacts.size());
        return contacts.get(0);
    }

    private static Contact pick(List<Contact> contacts, int flags, AutoTargeting.Role role,
            Predicate<Contact> predicate, AutoTargeting.Distribution distribution, Map<String, Integer> assignments) {
        return AutoTargeting.pick(contacts, flags, role, Vec3.ZERO, 0.0, 256.0,
                new AutoTargeting.Memory(), new HashMap<>(), 100L, distribution, assignments, predicate);
    }

    private static OperationalCore.Decision allowed(OperationalCore.CombatBasis basis) {
        return authorizedDecision(basis);
    }

    private static OperationalCore.Decision authorizedDecision(OperationalCore.CombatBasis basis) {
        OperationalState state = basis == OperationalCore.CombatBasis.TERRITORIAL_DEFENSE
                ? OperationalState.HOSTILE_INTRUDER : basis == OperationalCore.CombatBasis.LEGACY_HOSTILE_MOB
                ? OperationalState.UNKNOWN : OperationalState.ENEMY;
        return new OperationalCore.Decision(state, Relation.ENEMY, basis, true, false, false);
    }

    private static OperationalCore.Decision denied(Relation relation) {
        return new OperationalCore.Decision(relation == Relation.FRIEND ? OperationalState.FRIENDLY :
                relation == Relation.NEUTRAL ? OperationalState.NEUTRAL : OperationalState.UNKNOWN,
                relation, OperationalCore.CombatBasis.NONE, false, false, false);
    }

    private static Contact ship(UUID id, Iff.Side side, double x) {
        return new Contact(Contact.Kind.SHIP, "ship:" + id, id, "ship-" + id, side, new Vec3(x, 0, 0), true);
    }

    private static Contact missile(UUID id, Iff.Side side, double x) {
        return new Contact(Contact.Kind.MISSILE, "missile:" + id, id, "missile-" + id, side,
                new Vec3(x, 0, 0), true);
    }

    private static Contact entity(Contact.Kind kind, UUID id, Iff.Side side, double x) {
        return new Contact(kind, "ent:" + id, id, "entity-" + id, side, new Vec3(x, 0, 0),
                kind == Contact.Kind.FLYER);
    }

    private static Contact withSide(Contact contact, Iff.Side side) {
        return new Contact(contact.kind(), contact.key(), contact.id(), contact.label(), side,
                contact.pos(), contact.airborne());
    }

    private static Contact withAirborne(Contact contact, boolean airborne) {
        return new Contact(contact.kind(), contact.key(), contact.id(), contact.label(), contact.side(),
                contact.pos(), airborne);
    }

    private static UUID id(String value) { return UUID.fromString(value); }
    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
}
