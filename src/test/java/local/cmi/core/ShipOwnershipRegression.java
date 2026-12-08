package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Pure ownership/IFF policy checks; does not start Minecraft. */
public final class ShipOwnershipRegression {
    private static void check(boolean value, String label) { if (!value) throw new AssertionError(label); }

    public static void main(String[] args) throws Exception {
        UUID ownerX=UUID.randomUUID(), shooter=UUID.randomUUID();
        check(ShipOwnership.ownerRelation(shooter,ownerX,false,true)==Relation.ENEMY,"legacy policy helper still maps its explicit input to ENEMY");
        check(ShipOwnership.ownerRelation(shooter,ownerX,false,false)==Relation.NEUTRAL,"legacy policy helper still maps absent hostility input to NEUTRAL");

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
        check(combat.contains("nativePlayerSide(l,allegiance,c.owner())==Iff.Side.FRIEND")&&
                combat.contains("online->Iff.player(level,allegiance,online)")&&
                combat.contains("id->Iff.playerId(level,allegiance,id)")&&
                combat.contains("FtbDiplomacyAdapter.assessPair(a.owner(), c.owner())"),
                "online native player/name/scoreboard IFF, offline UUID IFF, and current FTB pair facts resolve known owners");
        System.out.println("Ship ownership policy regression checks passed");
    }
}
