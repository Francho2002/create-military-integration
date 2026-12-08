package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Pure ownership/IFF policy checks; does not start Minecraft. */
public final class ShipOwnershipRegression {
    private static void check(boolean value, String label) { if (!value) throw new AssertionError(label); }

    public static void main(String[] args) throws Exception {
        UUID ownerX=UUID.randomUUID(), shooter=UUID.randomUUID();
        CmiData data=new CmiData();

        data.hostile(shooter,ownerX,true);
        check(data.enemy(shooter,ownerX),"hostile UUID true");
        check(ShipOwnership.ownerRelation(shooter,ownerX,false,data.enemy(shooter,ownerX))==Relation.ENEMY,"hostile owned target is enemy");
        data.hostile(shooter,ownerX,false);
        check(!data.enemy(shooter,ownerX),"hostile UUID false");
        check(ShipOwnership.ownerRelation(shooter,ownerX,false,data.enemy(shooter,ownerX))==Relation.NEUTRAL,"non-hostile owned target is neutral");

        check(ShipOwnership.ownerRelation(shooter,null,false,true)==Relation.UNKNOWN,"unowned target remains unknown despite hostility flag");
        check(ShipOwnership.ownerRelation(null,ownerX,false,true)==Relation.UNKNOWN,"missing shooter owner remains unknown");
        check(ShipOwnership.ownerRelation(ownerX,ownerX,false,true)==Relation.FRIEND,"same owner remains friend");
        check(ShipOwnership.ownerRelation(shooter,ownerX,true,true)==Relation.FRIEND,"IFF/FTB friend overrides explicit hostility");

        String commands=Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String combat=Files.readString(Path.of("src/main/java/local/cmi/core/CombatServices.java"));
        check(commands.contains("Commands.literal(\"ships\")")&&commands.contains("SubLevelContainer.getContainer(level)"),"ships command enumerates Sable container");
        check(!commands.contains("Commands.literal(\"shipowner\")"),"Sable owner assignment command is removed");
        check(!commands.contains("Commands.literal(\"hostile\")")&&!commands.contains("Commands.literal(\"hostileuuid\")"),"legacy CMI hostility commands are removed");
        check(commands.contains("Commands.literal(\"relation\")"),"read-only relation diagnostic registered");
        check(commands.contains("SableOwnershipAdapter.mayClaimBlock")&&commands.contains("/cmi claim only applies to world blocks"),"claim refuses Sable sublevels but retains land path");
        check(combat.contains("SableOwnershipAdapter.resolve(level,subLevelId)"),"block component authority resolves through Sable Cleanup");
        check(combat.contains("Iff.playerId(l,allegiance,c.owner())==Iff.Side.FRIEND")&&combat.contains("FtbDiplomacyAdapter.resolve(a.owner(),c.owner())"),"native IFF friendship and FTB diplomacy resolve known owners");
        System.out.println("Ship ownership policy regression checks passed");
    }
}
