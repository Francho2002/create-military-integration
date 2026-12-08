package local.cmi.core;

import java.util.UUID;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.OperationalState;

/** Deterministic regressions for the production operational classifier and combat gate. */
public final class OperationalCoreRegression {
    private static int assertions;
    private static final UUID OBSERVER = id("10000000-0000-0000-0000-000000000001");
    private static final UUID TARGET = id("20000000-0000-0000-0000-000000000002");
    private static final UUID PLATFORM = id("30000000-0000-0000-0000-000000000003");
    private static final UUID SABLE_TARGET = id("40000000-0000-0000-0000-000000000004");

    private OperationalCoreRegression() {}

    public static void main(String[] args) {
        ownUnit();
        ownPlatform();
        historicalPlatformIdentity();
        diplomaticAlly();
        nativeIffAlly();
        neutralMutuality();
        unilateralOutgoing();
        unilateralIncoming();
        reciprocalWarClaimedAndUnclaimed();
        policies();
        alliedIntruderAndExit();
        changesAreFresh();
        identityAndManagerFailures();
        removedAndOtherDimensionTargets();
        thirdPartyPvpAndColony();
        defenseDoesNotAuthorizeStructureOrRetaliation();
        projectileHistoryAndNeutralization();
        launchAttributionLifecycle();
        territoryUnknownFailsClosed();
        hostileMobAndStaleSnapshot();
        if (assertions < 43) throw new AssertionError("Expected at least 43 operational cases, got " + assertions);
        System.out.println("Operational core regression passed: " + assertions + " assertions");
    }

    private static void ownUnit() {
        var d = evaluate(base().target(identity(OBSERVER, null, true)).build());
        check(d.state() == OperationalState.FRIENDLY && !d.combatAuthorized(), "same owner is friendly");
    }

    private static void ownPlatform() {
        var e = base().targetId(new TargetId(TargetId.Kind.SABLE, SABLE_TARGET))
                .target(identity(TARGET, PLATFORM, true)).observer(identity(OBSERVER, PLATFORM, true)).build();
        var d = evaluate(e);
        check(d.state() == OperationalState.FRIENDLY && !d.combatAuthorized(), "same Sable platform is friendly");
    }

    private static void historicalPlatformIdentity() {
        Actor historicalObserver=Actor.historicalLaunch(OBSERVER,"old-iff",PLATFORM);
        Actor currentTarget=new Actor(TARGET,"current-iff",PLATFORM);
        Actor historicalTarget=Actor.historicalLaunch(TARGET,"old-iff",PLATFORM);
        Actor currentObserver=new Actor(OBSERVER,"current-iff",PLATFORM);
        check(!CombatServices.samePlatformFriendly(historicalObserver,currentTarget,false),
                "historical observer platform does not imply current membership by the target");
        check(!CombatServices.samePlatformFriendly(currentObserver,historicalTarget,true),
                "historical target platform remains excluded symmetrically");
        check(CombatServices.samePlatformFriendly(currentObserver,currentTarget,false),
                "two current actors on the same platform retain the shared-platform friend rule");
        check(!CombatServices.samePlatformFriendly(currentObserver,currentTarget,true),
                "projectile target exclusion remains in place for current platform actors");
        check(!historicalObserver.hasCurrentPlatformMembership()&&
                        historicalTarget.hasCurrentPlatformMembership()==false&&currentObserver.hasCurrentPlatformMembership(),
                "historical launch platforms are not treated as current membership evidence");
        check(CombatServices.resolveKnownOwnerRelation(OBSERVER,OBSERVER,false,Relation.NEUTRAL)==Relation.FRIEND&&
                        CombatServices.resolveKnownOwnerRelation(OBSERVER,TARGET,true,Relation.ENEMY)==Relation.FRIEND&&
                        CombatServices.resolveKnownOwnerRelation(OBSERVER,TARGET,false,Relation.NEUTRAL)==Relation.NEUTRAL,
                "owner and native IFF friendship remain while platform history alone does not change relation");

        var historicObserverDecision=evaluate(base().targetId(new TargetId(TargetId.Kind.SABLE,SABLE_TARGET))
                .observer(identity(OBSERVER,PLATFORM,true,true)).target(identity(TARGET,PLATFORM,true)).build());
        var historicTargetDecision=evaluate(base().targetId(new TargetId(TargetId.Kind.SABLE,SABLE_TARGET))
                .observer(identity(OBSERVER,PLATFORM,true)).target(identity(TARGET,PLATFORM,true,true)).build());
        var diplomaticAllyOnSharedPlatform=evaluate(base().targetId(new TargetId(TargetId.Kind.SABLE,SABLE_TARGET))
                .observer(identity(OBSERVER,PLATFORM,true,true)).target(identity(TARGET,PLATFORM,true))
                .relation(Relation.FRIEND).build());
        check(historicObserverDecision.state()!=OperationalState.FRIENDLY&&
                        historicTargetDecision.state()!=OperationalState.FRIENDLY&&
                        diplomaticAllyOnSharedPlatform.state()==OperationalState.FRIENDLY,
                "OperationalCore excludes historical platform evidence for observer and target");
    }

    private static void diplomaticAlly() {
        var d = evaluate(base().relation(Relation.FRIEND).build());
        check(d.state() == OperationalState.FRIENDLY && d.basis() == OperationalCore.CombatBasis.NONE,
                "reciprocal diplomatic ally is not attackable");
    }

    private static void nativeIffAlly() {
        var d = evaluate(base().relation(Relation.FRIEND).incoming(true).build());
        check(d.state() == OperationalState.FRIENDLY && !d.combatAuthorized(),
                "native IFF friendship outranks an inconsistent hostile marker");
    }

    private static void neutralMutuality() {
        var d = evaluate(base().build());
        check(d.state() == OperationalState.NEUTRAL && !d.combatAuthorized(), "neutral teams do not gain automatic authorization");
    }

    private static void unilateralOutgoing() {
        var d = evaluate(base().relation(Relation.ENEMY).outgoing(true).build());
        check(d.state() == OperationalState.NEUTRAL && d.combatAuthorized() &&
                        d.basis() == OperationalCore.CombatBasis.DIRECTED_HOSTILITY && !d.structuralDamageAuthorized(),
                "outgoing unilateral hostility permits conditioned combat, not war or structural damage");
    }

    private static void unilateralIncoming() {
        var d = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.WARNING).build());
        check(d.state() == OperationalState.HOSTILE_INTRUDER && !d.combatAuthorized(),
                "incoming unilateral hostility is contextual but WARNING alone grants no combat authority");
    }

    private static void reciprocalWarClaimedAndUnclaimed() {
        var claimed = evaluate(base().relation(Relation.ENEMY).outgoing(true).incoming(true).war(true)
                .ownClaim(true).protection(protection(false, false, true, true)).build());
        var unclaimed = evaluate(base().relation(Relation.ENEMY).outgoing(true).incoming(true).war(true)
                .territory(knownOutside()).build());
        check(claimed.state() == OperationalState.ENEMY && claimed.combatAuthorized() &&
                        claimed.territorialCombatException(), "reciprocal war is combat-authorized against a specific intruder in a claim");
        check(unclaimed.state() == OperationalState.ENEMY && unclaimed.combatAuthorized(),
                "reciprocal war is recognized in unclaimed territory");
    }

    private static void policies() {
        var open = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.OPEN).build());
        var warning = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.WARNING).build());
        var defensive = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE).build());
        check(open.state() == OperationalState.NEUTRAL && !open.combatAuthorized(), "OPEN permits entry without defense authority");
        check(warning.state() == OperationalState.HOSTILE_INTRUDER && !warning.combatAuthorized(), "WARNING identifies but does not authorize an incursion");
        check(defensive.state() == OperationalState.HOSTILE_INTRUDER && defensive.combatAuthorized() &&
                        defensive.basis() == OperationalCore.CombatBasis.TERRITORIAL_DEFENSE,
                "DEFENSIVE permits target-specific combat against the current intruder");
    }

    private static void alliedIntruderAndExit() {
        var ally = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE)
                .relation(Relation.FRIEND).memberOrAlly(true).build());
        var left = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE)
                .ownClaim(false).build());
        check(ally.state() == OperationalState.FRIENDLY && !ally.combatAuthorized(), "allied intruder stays protected");
        check(left.state() == OperationalState.NEUTRAL && !left.combatAuthorized() && !left.territorialCombatException(),
                "leaving the defended claim revokes contextual defense");
    }

    private static void changesAreFresh() {
        var oldWar = evaluate(base().relation(Relation.ENEMY).outgoing(true).incoming(true).war(true)
                .territory(knownOutside()).build());
        var endedWar = evaluate(base().relation(Relation.NEUTRAL).outgoing(false).incoming(false).war(false)
                .territory(knownOutside()).build());
        var changedOwner = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE)
                .ownClaim(false).build());
        var changedFaction = evaluate(base().relation(Relation.UNKNOWN).available(false).outgoing(false)
                .incoming(false).war(false).build());
        var changedPolicy = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.WARNING).build());
        check(oldWar.combatAuthorized() && !endedWar.combatAuthorized(), "war removal is observed before the next decision");
        check(!changedOwner.combatAuthorized(), "territorial owner change revokes the exception");
        check(!changedFaction.combatAuthorized(), "effective faction change invalidates prior hostility");
        check(!changedPolicy.combatAuthorized(), "policy change from DEFENSIVE to WARNING takes effect immediately");
    }

    private static void identityAndManagerFailures() {
        var provisional = evaluate(base().target(identity(TARGET, PLATFORM, false)).build());
        var unknownOwner = evaluate(base().target(identity(null, null, false)).relation(Relation.UNKNOWN)
                .outgoing(false).incoming(false).build());
        var noTerritoryManager = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE)
                .territory(new OperationalCore.Territory(false, false, false,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE,false))
                .protection(protection(true, false, false, true)).build());
        check(!provisional.combatAuthorized(), "provisional Sable identity cannot authorize combat");
        check(unknownOwner.state() == OperationalState.UNKNOWN && !unknownOwner.combatAuthorized(), "unknown owner is restrictive");
        check(!noTerritoryManager.combatAuthorized() && noTerritoryManager.state() == OperationalState.UNKNOWN,
                "unavailable territorial manager fails closed");
    }

    private static void removedAndOtherDimensionTargets() {
        var removed = evaluate(base().current(false).build());
        var otherDimension = evaluate(base().territory(new OperationalCore.Territory(false, false, false,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE,false))
                .protection(protection(true, true, false, true)).build());
        check(!removed.combatAuthorized() && removed.state() == OperationalState.UNKNOWN,
                "target removed after detection is not authorized");
        check(!otherDimension.combatAuthorized() && otherDimension.state() == OperationalState.UNKNOWN,
                "indeterminate cross-dimension territorial context fails closed");
    }

    private static void thirdPartyPvpAndColony() {
        var thirdParty = evaluate(base().relation(Relation.ENEMY).outgoing(true)
                .territory(knownOutside()).protection(protection(false, false, false, true)).build());
        var pvp = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE)
                .protection(protection(false, true, true, true)).build());
        var colony = evaluate(base().relation(Relation.ENEMY).outgoing(true)
                .protection(protection(true, false, false, false)).build());
        check(!thirdParty.combatAuthorized() && !thirdParty.territorialCombatException(),
                "third-party protected territory cannot use the defender's exception");
        check(!pvp.combatAuthorized(), "applicable PvP restriction remains authoritative");
        check(!colony.combatAuthorized(), "MineColonies/independent protection remains authoritative");
    }

    private static void defenseDoesNotAuthorizeStructureOrRetaliation() {
        var defense = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE).build());
        var unilateralAtBase = evaluate(base().relation(Relation.NEUTRAL).outgoing(false).incoming(true)
                .territory(knownOutside()).build());
        check(defense.combatAuthorized() && !defense.structuralDamageAuthorized(),
                "territorial defense is combat-only and cannot damage structures");
        check(!unilateralAtBase.combatAuthorized() && !unilateralAtBase.structuralDamageAuthorized(),
                "hostility does not permit structural retaliation against a base");
    }

    private static void projectileHistoryAndNeutralization() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putUUID("cmiOwner", OBSERVER);
        tag.putUUID("cmiPlatform", PLATFORM);
        tag.putString("cmiIff", "HISTORICAL-IFF");
        tag.putInt("cmiLaunchAttributionVersion", 1);
        Actor actor = CombatServices.projectileActor(tag, () -> new Actor(TARGET, "CURRENT-IFF", SABLE_TARGET));
        check(actor.owner().equals(OBSERVER) && actor.platform().equals(PLATFORM) && actor.iff().equals("HISTORICAL-IFF") && actor.historicalLaunch(),
                "historical projectile author/platform/IFF are not reassigned to current platform owner");
        check(CombatServices.identityConfirmation(true,true,false)&&
                        !CombatServices.identityConfirmation(true,false,false)&&
                        CombatServices.identityConfirmation(true,false,true),
                "accredited launch author survives a platform-owner change while an unconfirmed active platform is rejected");
        check(!CombatServices.samePlatformFriendly(PLATFORM, PLATFORM, true) &&
                        CombatServices.samePlatformFriendly(PLATFORM, PLATFORM, false),
                "a projectile's historical launch platform cannot override its credited author");
        check(CombatServices.usesProjectileAttribution(false,true) &&
                        !CombatServices.samePlatformFriendly(PLATFORM,PLATFORM,
                                CombatServices.usesProjectileAttribution(false,true)),
                "recognized non-Projectile CBC munitions use historical attribution without platform friendship");
        var isolated = new net.minecraft.nbt.CompoundTag();
        isolated.putUUID("cmiOwner", OBSERVER);
        check(CombatServices.projectileAuthor(isolated)==null &&
                        CombatServices.projectileActor(isolated,()->new Actor(TARGET,"native",null)).owner().equals(TARGET),
                "an isolated historical owner UUID is rejected in favor of the native projectile owner");
        var unknownVersion = tag.copy(); unknownVersion.putInt("cmiLaunchAttributionVersion",99);
        check(CombatServices.projectileAuthor(unknownVersion)==null,
                "unknown historical attribution formats do not grant identity");
        var malformedPlatform = tag.copy(); malformedPlatform.putString("cmiPlatform","not-a-uuid");
        check(CombatServices.projectileAuthor(malformedPlatform)==null,
                "malformed historical platform metadata does not grant identity");
        var decision = evaluate(intruder(FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE).build());
        check(decision.combatAuthorized() && !decision.neutralizationAuthorized(),
                "defensive territorial combat remains independent from destructive authorization");
        check(!NeutralizationPolicy.authorizes("createbigcannons:autocannon_bullet",true,true,true,true,
                        Relation.NEUTRAL,false),
                "a defensive intruder is not neutralizable without the pre-existing hostile relation");
        check(NeutralizationPolicy.authorizes("createbigcannons:autocannon_bullet",true,true,true,true,
                        Relation.ENEMY,false),
                "a currently hostile, attributed, unprotected, whitelisted projectile remains neutralizable");
        check(!NeutralizationPolicy.authorizes("projectexplosive:small_bomb",true,true,true,true,
                        Relation.ENEMY,false),
                "generic neutralization remains closed to Project Explosive despite projectile recognition");
        check(!NeutralizationPolicy.authorizes("createbigcannons:autocannon_bullet",true,true,true,true,
                        Relation.NEUTRAL,true) &&
                        !NeutralizationPolicy.authorizes("createbigcannons:autocannon_bullet",false,true,true,true,
                                Relation.ENEMY,false),
                "protected or stale targets remain blocked at the production neutralization gate");
        check(!NeutralizationPolicy.authorizes("createbigcannons:autocannon_bullet",true,true,false,true,
                        Relation.ENEMY,false) &&
                        !NeutralizationPolicy.authorizes("createbigcannons:autocannon_bullet",true,true,true,false,
                                Relation.ENEMY,false),
                "unconfirmed attacker identity and unknown target attribution both fail closed");
        check(!NeutralizationPolicy.allowsStrictHostileTargeting(true,true,true,Relation.NEUTRAL,false) &&
                        NeutralizationPolicy.allowsStrictHostileTargeting(true,true,true,Relation.ENEMY,false),
                "the separate PE hostile-target gate excludes contextual defense while retaining enemy targets");
        boolean[] discarded = {false};
        check(!NeutralizationPolicy.executeIfAuthorized("createbigcannons:autocannon_bullet",true,true,
                        true,true,Relation.NEUTRAL,false,()->discarded[0]=true) && !discarded[0],
                "the production neutralize action does not discard a territorially defensive but non-hostile target");
        check(NeutralizationPolicy.executeIfAuthorized("createbigcannons:autocannon_bullet",true,true,
                        true,true,Relation.ENEMY,false,()->discarded[0]=true) && discarded[0],
                "the production neutralize action executes only after its independent strict gate passes");
    }

    private static void hostileMobAndStaleSnapshot() {
        var mob = evaluate(base().target(identity(null, null, false)).relation(Relation.ENEMY)
                .outgoing(false).incoming(false).legacyMob(true).build());
        var stale = evaluate(base().relation(Relation.ENEMY).outgoing(true).current(false).build());
        var unknownTerritoryMob=evaluate(base().target(identity(null,null,false)).relation(Relation.ENEMY)
                .legacyMob(true).territory(new OperationalCore.Territory(false,false,false,
                        FtbDiplomacyProperties.TerritorialPolicy.WARNING,false))
                .protection(protection(false,false,false,false)).build());
        check(mob.state() == OperationalState.UNKNOWN && mob.combatAuthorized() &&
                        mob.basis() == OperationalCore.CombatBasis.LEGACY_HOSTILE_MOB,
                "ownerless hostile mob retains legacy combat behavior but remains unidentified");
        check(!stale.combatAuthorized() && !stale.transitAuthorized(),
                "stale radar contact cannot authorize combat or transit");
        check(!unknownTerritoryMob.combatAuthorized()&&!unknownTerritoryMob.transitAuthorized(),
                "known hostile-mob behavior does not authorize actions when territory is indeterminate");
    }

    private static void launchAttributionLifecycle() {
        var legacy=new net.minecraft.nbt.CompoundTag();
        legacy.putUUID("cmiOwner",OBSERVER);legacy.putString("cmiIff","old-iff");legacy.putUUID("cmiPlatform",PLATFORM);
        var before=legacy.copy();boolean[] markerCalled={false};
        Actor preserved=CombatServices.preserveOrRecordLaunchAttribution(legacy,new Actor(TARGET,"new-iff",SABLE_TARGET),false,
                tag->{markerCalled[0]=true;return CombatServices.markLaunchAttribution(tag,false);});
        check(preserved!=null&&preserved.owner().equals(OBSERVER)&&preserved.historicalLaunch()&&legacy.equals(before)&&!markerCalled[0],
                "valid legacy historical tuple is read unchanged and is not reconstructed during flight");
        check(CombatServices.requiresLaunchAttribution(new net.minecraft.nbt.CompoundTag()),
                "missing historical attribution is identified for one-time capture");

        var incomplete=new net.minecraft.nbt.CompoundTag();
        incomplete.putUUID("cmiOwner",OBSERVER);incomplete.putString("cmiPlatform","invalid-stale-platform");
        check(CombatServices.projectileAuthor(incomplete)==null&&CombatServices.requiresLaunchAttribution(incomplete),
                "incomplete historical metadata does not resolve as a launch author");
        markerCalled[0]=false;
        Actor failed=CombatServices.preserveOrRecordLaunchAttribution(incomplete,new Actor(TARGET,"new-iff",SABLE_TARGET),false,
                tag->{markerCalled[0]=true;return CombatServices.markLaunchAttribution(tag,false);});
        check(failed==null&&!markerCalled[0]&&!incomplete.hasUUID("cmiOwner")&&
                        !incomplete.contains("cmiIff")&&!incomplete.contains("cmiPlatform")&&
                        !incomplete.contains("cmiLaunchAttributionVersion"),
                "failed identity accreditation writes no historical fields and clears incompatible residual metadata");

        markerCalled[0]=false;
        Actor markerRejected=CombatServices.preserveOrRecordLaunchAttribution(incomplete,new Actor(TARGET,"new-iff",SABLE_TARGET),true,
                tag->{markerCalled[0]=true;return CombatServices.markLaunchAttribution(tag,false);});
        check(markerRejected==null&&markerCalled[0]&&!incomplete.contains("cmiOwner")&&
                        !incomplete.contains("cmiIff")&&!incomplete.contains("cmiPlatform")&&
                        !incomplete.contains("cmiLaunchAttributionVersion"),
                "a rejected launch marker is handled and the partial attribution tuple is removed");
        Actor invalidMarker=CombatServices.preserveOrRecordLaunchAttribution(incomplete,new Actor(TARGET,"new-iff",SABLE_TARGET),true,
                tag->{tag.putInt("cmiLaunchAttributionVersion",99);return true;});
        check(invalidMarker==null&&!incomplete.contains("cmiOwner")&&!incomplete.contains("cmiIff")&&
                        !incomplete.contains("cmiPlatform")&&!incomplete.contains("cmiLaunchAttributionVersion"),
                "a nominally successful but unsupported marker cannot leave an invalid historical record");

        Actor recorded=CombatServices.preserveOrRecordLaunchAttribution(incomplete,new Actor(OBSERVER,"launch-iff",PLATFORM),true,
                tag->CombatServices.markLaunchAttribution(tag,true));
        check(recorded!=null&&recorded.owner().equals(OBSERVER)&&recorded.platform().equals(PLATFORM)&&
                        recorded.iff().equals("launch-iff")&&recorded.historicalLaunch()&&
                        incomplete.getInt("cmiLaunchAttributionVersion")==1,
                "successful one-time capture stores a complete versioned historical tuple");
        before=incomplete.copy();markerCalled[0]=false;
        Actor stillRecorded=CombatServices.preserveOrRecordLaunchAttribution(incomplete,new Actor(TARGET,"changed",SABLE_TARGET),false,
                tag->{markerCalled[0]=true;return false;});
        check(stillRecorded!=null&&stillRecorded.owner().equals(OBSERVER)&&incomplete.equals(before)&&!markerCalled[0],
                "later platform-owner changes do not rewrite a credited launch author during flight");
    }

    private static void territoryUnknownFailsClosed() {
        var decision=evaluate(base().relation(Relation.ENEMY).war(true)
                .territory(new OperationalCore.Territory(false,false,false,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE,true))
                .protection(protection(false,false,false,false)).build());
        check(decision.state()==OperationalState.UNKNOWN&&!decision.combatAuthorized()&&!decision.transitAuthorized(),
                "unknown territory denies final combat and transit even when all protection indicators are permissive");
    }

    private static Builder intruder(FtbDiplomacyProperties.TerritorialPolicy policy) {
        return base().relation(Relation.NEUTRAL).outgoing(false).incoming(true).war(false).ownClaim(true)
                .policy(policy).protection(protection(false, false, true, true));
    }

    private static OperationalCore.Territory knownOutside() {
        return new OperationalCore.Territory(true, false, false,
                FtbDiplomacyProperties.TerritorialPolicy.WARNING,false);
    }

    private static OperationalCore.Protection protection(boolean independent, boolean pvp, boolean iff, boolean ftb) {
        return new OperationalCore.Protection(independent, pvp, iff, ftb);
    }

    private static Builder base() {
        return new Builder();
    }

    private static OperationalCore.Decision evaluate(OperationalCore.Evidence evidence) {
        return OperationalCore.evaluate(evidence);
    }

    private static final class Builder {
        private TargetId targetId = new TargetId(TargetId.Kind.ENTITY, id("50000000-0000-0000-0000-000000000005"));
        private boolean current = true;
        private OperationalCore.Identity observer = identity(OBSERVER, null, true);
        private OperationalCore.Identity target = identity(TARGET, null, true);
        private Relation relation = Relation.NEUTRAL;
        private boolean available = true, outgoing, incoming, war, contradictory, legacyMob, memberOrAlly;
        private boolean defensiveAllowed;
        private OperationalCore.Territory territory = knownOutside();
        private OperationalCore.Protection protection = new OperationalCore.Protection(false, false, false, false);

        Builder targetId(TargetId value) { targetId = value; return this; }
        Builder current(boolean value) { current = value; return this; }
        Builder observer(OperationalCore.Identity value) { observer = value; return this; }
        Builder target(OperationalCore.Identity value) { target = value; return this; }
        Builder relation(Relation value) { relation = value; return this; }
        Builder available(boolean value) { available = value; return this; }
        Builder outgoing(boolean value) { outgoing = value; return this; }
        Builder incoming(boolean value) { incoming = value; return this; }
        Builder war(boolean value) { war = value; return this; }
        Builder contradictory(boolean value) { contradictory = value; return this; }
        Builder legacyMob(boolean value) { legacyMob = value; return this; }
        Builder memberOrAlly(boolean value) {
            memberOrAlly = value;
            territory = new OperationalCore.Territory(territory.known(),territory.targetInsideObserverClaim(),value,
                    territory.policy(),territory.defensiveCombatAllowed());
            return this;
        }
        Builder defensiveAllowed(boolean value) { defensiveAllowed = value; return this; }
        Builder territory(OperationalCore.Territory value) { territory = value; return this; }
        Builder ownClaim(boolean value) {
            territory = new OperationalCore.Territory(true, value, memberOrAlly,
                    FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE,defensiveAllowed);
            return this;
        }
        Builder policy(FtbDiplomacyProperties.TerritorialPolicy value) {
            territory = new OperationalCore.Territory(territory.known(), territory.targetInsideObserverClaim(),
                    territory.targetIsClaimMemberOrAlly(), value,
                    value==FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE&&territory.targetInsideObserverClaim());
            return this;
        }
        Builder protection(OperationalCore.Protection value) { protection = value; return this; }
        OperationalCore.Evidence build() {
            return new OperationalCore.Evidence(targetId, current, observer, target,
                    new OperationalCore.Diplomacy(available, relation, outgoing, incoming, war, contradictory),
                    territory, protection, legacyMob);
        }
    }

    private static OperationalCore.Identity identity(UUID owner, UUID platform, boolean confirmed) {
        return new OperationalCore.Identity(owner, platform, confirmed);
    }
    private static OperationalCore.Identity identity(UUID owner,UUID platform,boolean confirmed,boolean historicalLaunch){
        return new OperationalCore.Identity(owner,platform,confirmed,historicalLaunch);
    }
    private static UUID id(String value) { return UUID.fromString(value); }
    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
}
