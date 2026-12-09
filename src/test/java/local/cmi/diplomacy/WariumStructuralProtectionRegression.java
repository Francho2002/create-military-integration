package local.cmi.diplomacy;

import java.util.UUID;
import local.cmi.core.Relation;

/** Deterministic regression of production territorial gates used by structural damage routes. */
public final class WariumStructuralProtectionRegression {
    private static int assertions;
    private static final UUID ATTACKER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID TERRITORY_TEAM = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");

    private WariumStructuralProtectionRegression() {}

    public static void main(String[] args) {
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
