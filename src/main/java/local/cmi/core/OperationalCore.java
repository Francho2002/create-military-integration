package local.cmi.core;

import java.util.UUID;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.OperationalState;

/**
 * Pure operational classification and target-specific combat decision. World state is supplied
 * by CombatServices after resolving the TargetId afresh; this class owns no cache or persistence.
 */
public final class OperationalCore {
    private OperationalCore() {}

    public enum CombatBasis { NONE, DIRECTED_HOSTILITY, RECIPROCAL_WAR, TERRITORIAL_DEFENSE, LEGACY_HOSTILE_MOB }

    public record Identity(UUID owner, UUID platform, boolean confirmed, boolean historicalLaunch) {
        public Identity(UUID owner, UUID platform, boolean confirmed) {
            this(owner, platform, confirmed, false);
        }
    }

    public record Diplomacy(boolean available, Relation observerRelation,
                            boolean observerHostileToTarget, boolean targetHostileToObserver,
                            boolean reciprocalWar, boolean contradictory) {
        public Diplomacy {
            observerRelation = observerRelation == null ? Relation.UNKNOWN : observerRelation;
        }
    }

    /** Territory is evaluated at the freshly resolved target's physical position and dimension. */
    public record Territory(boolean known, boolean targetInsideObserverClaim,
                            boolean targetIsClaimMemberOrAlly,
                            FtbDiplomacyProperties.TerritorialPolicy policy,
                            boolean defensiveCombatAllowed) {
        public Territory {
            policy = policy == null ? FtbDiplomacyProperties.TerritorialPolicy.WARNING : policy;
        }
    }

    /** These protections are separate so only the two territorial signals can be target-scoped. */
    public record Protection(boolean independent, boolean pvp, boolean iffClaim, boolean ftbTerritory) {}

    public record Evidence(TargetId targetId, boolean targetCurrent,
                           Identity observer, Identity target, Diplomacy diplomacy,
                           Territory territory, Protection protection,
                           boolean legacyHostileMob) {}

    public record Decision(OperationalState state, Relation relation, CombatBasis basis,
                           boolean combatAuthorized, boolean transitAuthorized,
                           boolean territorialCombatException) {
        /** Combat authorization is never structural-damage or projectile-neutralization authority. */
        public boolean structuralDamageAuthorized() { return false; }
        public boolean neutralizationAuthorized() { return false; }
    }

    public static Decision evaluate(Evidence e) {
        if (e == null) return denied(Relation.UNKNOWN);
        Relation relation = e.diplomacy() == null ? Relation.UNKNOWN : e.diplomacy().observerRelation();
        if (!e.targetCurrent() || e.targetId() == null || e.targetId().kind() == null || e.targetId().uuid() == null ||
                e.observer() == null || e.observer().owner() == null || !e.observer().confirmed() ||
                e.target() == null || e.diplomacy() == null || e.protection() == null || e.territory() == null)
            return denied(relation);

        boolean sameOwner = e.observer().owner().equals(e.target().owner());
        boolean samePlatform = !e.observer().historicalLaunch() && !e.target().historicalLaunch() &&
                e.observer().platform() != null &&
                e.observer().platform().equals(e.target().platform()) &&
                e.targetId().kind() == TargetId.Kind.SABLE;
        boolean sameOwnerOrPlatform = sameOwner || samePlatform;
        boolean contradictory = e.diplomacy().contradictory();
        boolean identitiesKnown = e.target().owner() != null && e.target().confirmed() && e.diplomacy().available();
        boolean hostileMob = e.legacyHostileMob() && e.target().owner() == null && relation == Relation.ENEMY;
        boolean incomingIntruder = identitiesKnown && !contradictory && !sameOwnerOrPlatform &&
                relation != Relation.FRIEND &&
                e.diplomacy().targetHostileToObserver() && e.territory().known() &&
                e.territory().targetInsideObserverClaim() && !e.territory().targetIsClaimMemberOrAlly();

        OperationalState state;
        if (sameOwnerOrPlatform || relation == Relation.FRIEND) {
            state = OperationalState.FRIENDLY;
        } else if (!e.observer().confirmed() || !identitiesKnown && !hostileMob) {
            state = OperationalState.UNKNOWN;
        } else if (hostileMob) {
            state = OperationalState.UNKNOWN;
        } else if (!e.territory().known()) {
            state = OperationalState.UNKNOWN;
        } else if (identitiesKnown && !contradictory && e.diplomacy().reciprocalWar()) {
            state = OperationalState.ENEMY;
        } else if (incomingIntruder &&
                e.territory().policy() != FtbDiplomacyProperties.TerritorialPolicy.OPEN) {
            state = OperationalState.HOSTILE_INTRUDER;
        } else if (relation == Relation.UNKNOWN) {
            state = OperationalState.UNKNOWN;
        } else {
            state = OperationalState.NEUTRAL;
        }

        boolean defensivePolicy = e.territory().policy() == FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE;
        boolean defensiveAllowed = defensivePolicy && e.territory().defensiveCombatAllowed();
        boolean ownClaimException = identitiesKnown && !contradictory && incomingIntruder &&
                (e.diplomacy().reciprocalWar() || defensiveAllowed);
        boolean territoryException = !sameOwnerOrPlatform && ownClaimException;
        CombatBasis basis = CombatBasis.NONE;
        if (!sameOwnerOrPlatform && relation != Relation.FRIEND && !contradictory) {
            if (hostileMob) basis = CombatBasis.LEGACY_HOSTILE_MOB;
            else if (identitiesKnown && e.diplomacy().reciprocalWar()) basis = CombatBasis.RECIPROCAL_WAR;
            else if (identitiesKnown && e.diplomacy().observerHostileToTarget()) basis = CombatBasis.DIRECTED_HOSTILITY;
            else if (incomingIntruder && defensiveAllowed)
                basis = CombatBasis.TERRITORIAL_DEFENSE;
        }

        boolean territorialBlocked = e.protection().iffClaim() || e.protection().ftbTerritory();
        boolean blockedForCombat = e.protection().independent() || e.protection().pvp() ||
                territorialBlocked && !territoryException;
        boolean authorized = e.territory().known() && e.targetCurrent() && e.observer().confirmed() &&
                basis != CombatBasis.NONE && !blockedForCombat;
        // Corridor traversal retains the old stricter gate. Contextual defense never makes an
        // enemy hull penetrable and no classification snapshot can authorize the transit.
        boolean blockedForTransit = e.protection().independent() || e.protection().pvp() || territorialBlocked;
        boolean transit = e.territory().known() && e.targetCurrent() && e.observer().confirmed() && !blockedForTransit &&
                (hostileMob || identitiesKnown && relation == Relation.ENEMY);
        return new Decision(state, relation, basis, authorized, transit, territoryException);
    }

    private static Decision denied(Relation relation) {
        return new Decision(OperationalState.UNKNOWN, relation, CombatBasis.NONE, false, false, false);
    }
}
