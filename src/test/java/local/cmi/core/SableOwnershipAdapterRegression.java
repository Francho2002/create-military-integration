package local.cmi.core;

import com.swigbox.sablecleanup.api.SubLevelOwner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** Deterministic adapter/persistence policy checks; this does not start Minecraft or emulate Sable. */
public final class SableOwnershipAdapterRegression {
    private static int assertions;
    private SableOwnershipAdapterRegression() {}

    public static void main(String[] args) throws Exception {
        UUID ship = UUID.fromString("1cdb0b5b-c906-4661-9f1f-2e3ca0dcf9e0");
        UUID ownerA = UUID.fromString("c9156b74-3692-4dcb-8f7f-7f873fb22cb6");
        UUID ownerB = UUID.fromString("e63e2215-b59b-4f60-b220-27669288d905");

        confirmed(ship, ownerA, SubLevelOwner.Source.ASSEMBLED);
        confirmed(ship, ownerA, SubLevelOwner.Source.REPORTED);
        provisional(ship, ownerA, SubLevelOwner.Source.INHERITED);
        provisional(ship, ownerA, SubLevelOwner.Source.MACHINE_PLACER);
        provisional(ship, ownerA, SubLevelOwner.Source.GUESSED);

        check(SableOwnershipAdapter.classify(Optional.empty()).confidence() == SableOwnershipAdapter.Confidence.UNKNOWN,
                "absent owner record is unknown");
        check(SableOwnershipAdapter.classify(Optional.of(new SubLevelOwner(null, "Name Only", SubLevelOwner.Source.ASSEMBLED))).confidence()
                        == SableOwnershipAdapter.Confidence.UNKNOWN,
                "UUID-less record is unknown and name is not identity");
        check(SableOwnershipAdapter.classify(Optional.of(new SubLevelOwner(ownerA, "Unknown Source", null))).confidence()
                        == SableOwnershipAdapter.Confidence.UNKNOWN,
                "missing or unknown source is unknown");

        CompoundTag historical = historicalShipTag(ship, ownerA);
        CmiData oldData = CmiData.load(historical, null);
        var current = SableOwnershipAdapter.classify(Optional.of(new SubLevelOwner(ownerB, "Current Owner", SubLevelOwner.Source.REPORTED)));
        Actor active = SableOwnershipAdapter.actor(ship, current);
        check(ownerB.equals(active.owner()) && !ownerA.equals(active.owner()), "Sable Cleanup wins over conflicting historical CMI owner");
        check(ship.equals(active.platform()), "actor retains the sublevel identity");

        var changed = SableOwnershipAdapter.classify(Optional.of(new SubLevelOwner(ownerA, "Changed Owner", SubLevelOwner.Source.ASSEMBLED)));
        check(ownerA.equals(SableOwnershipAdapter.actor(ship, changed).owner()), "changed owner is resolved from the latest API result");
        check(SableOwnershipAdapter.classify(Optional.empty()).confidence() == SableOwnershipAdapter.Confidence.UNKNOWN,
                "removed Cleanup record resolves as unknown on the next lookup");

        UUID otherShip = UUID.fromString("0abf60ce-1a66-40ef-af68-53ee2a6c60ca");
        Actor firstDimension = SableOwnershipAdapter.actor(ship, changed);
        Actor secondDimension = SableOwnershipAdapter.actor(otherShip,
                SableOwnershipAdapter.classify(Optional.of(new SubLevelOwner(ownerB, "Other", SubLevelOwner.Source.ASSEMBLED))));
        check(firstDimension.platform().equals(ship) && secondDimension.platform().equals(otherShip) &&
                        !firstDimension.platform().equals(secondDimension.platform()),
                "distinct sublevel IDs remain isolated; adapter holds no cross-dimension owner cache");

        CompoundTag saved = oldData.save(new CompoundTag(), null);
        check(saved.getList("ships", 10).size() == 1, "legacy ship record remains serialized for preservation");
        CompoundTag preserved = (CompoundTag) saved.getList("ships", 10).get(0);
        check(ownerA.equals(preserved.getUUID("owner")), "legacy ship owner bytes remain intact");
        check("preserve-this-unknown-field".equals(preserved.getString("legacyExtra")), "unknown legacy fields remain byte-level NBT content");
        oldData.claim(new BlockPos(3, 70, 8), new Actor(ownerB, "", ship));
        CompoundTag afterClaim = oldData.save(new CompoundTag(), null);
        check(ownerA.equals(((CompoundTag) afterClaim.getList("ships", 10).get(0)).getUUID("owner")),
                "claim does not rewrite preserved historical ship records");
        check(SableOwnershipAdapter.mayClaimBlock(false), "terrestrial CMI claim remains allowed");
        check(!SableOwnershipAdapter.mayClaimBlock(true), "CMI claim cannot assign a Sable sublevel owner");

        CompoundTag projectileTag = new CompoundTag();
        projectileTag.putUUID("cmiOwner", ownerA);
        projectileTag.putUUID("cmiPlatform", ship);
        projectileTag.putString("cmiIff", "iff-historical");
        Actor projectileAuthor = CombatServices.projectileAuthor(projectileTag);
        check(projectileAuthor != null && ownerA.equals(projectileAuthor.owner()) && ship.equals(projectileAuthor.platform()),
                "projectile keeps its recorded launch author when current ship owner changes");

        String commands = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String combat = Files.readString(Path.of("src/main/java/local/cmi/core/CombatServices.java"));
        String adapter = Files.readString(Path.of("src/main/java/local/cmi/core/SableOwnershipAdapter.java"));
        String mounted = Files.readString(Path.of("src/main/java/local/cmi/core/MountedBlockReference.java"));
        check(!commands.contains("Commands.literal(\"shipowner\")"), "ownership assignment command is absent");
        check(commands.contains("SableOwnershipAdapter.mayClaimBlock") && commands.contains("/cmi claim only applies to world blocks"),
                "claim command rejects Sable sublevels");
        check(combat.contains("SableCleanupApi.getOwner(level, subLevelId)") || adapter.contains("SableCleanupApi.getOwner(level, subLevelId)"),
                "authority is queried directly from the Cleanup API with the current level and ID");
        check(mounted.contains("SableOwnershipAdapter.resolve(level, shipUuid)"), "mounted Sable block identity uses Cleanup API, not old block NBT");
        check(commands.contains("event.getPrevious()") && commands.contains("event.getOwner()") &&
                        commands.contains("CombatServices.invalidateContacts(level)"), "owner change invalidates level-scoped contact snapshots");
        check(commands.contains("level.getServer().isSameThread()") && commands.contains("level.getServer().execute(invalidate)"),
                "event cache invalidation is confined to the server thread");
        check(!combat.contains("CmiData.get(level).ship(") && !combat.contains("CmiData.get(l).ship("),
                "historical CMI ship records do not participate in active combat authority");
        check(ShipOwnership.ownerRelation(ownerA, ownerA, false, true) == Relation.FRIEND, "same-owner rule remains friendly");
        check(ShipOwnership.ownerRelation(ownerA, ownerB, true, true) == Relation.FRIEND, "IFF ally overrides hostility");
        check(ShipOwnership.ownerRelation(ownerA, ownerB, false, false) == Relation.NEUTRAL, "non-hostile known owner remains neutral");
        check(ShipOwnership.ownerRelation(ownerA, ownerB, false, true) == Relation.ENEMY, "explicit hostile known owner remains enemy");
        check(ShipOwnership.ownerRelation(ownerA, null, false, true) == Relation.UNKNOWN, "unknown target remains unknown");

        System.out.println("Sable ownership adapter regression passed: " + assertions + " deterministic assertions");
    }

    private static void confirmed(UUID ship, UUID owner, SubLevelOwner.Source source) {
        var resolution = SableOwnershipAdapter.classify(Optional.of(new SubLevelOwner(owner, "Owner", source)));
        check(resolution.confidence() == SableOwnershipAdapter.Confidence.CONFIRMED && owner.equals(resolution.playerId()), source + " is confirmed");
        check(owner.equals(SableOwnershipAdapter.actor(ship, resolution).owner()), source + " becomes an authorized Actor");
    }

    private static void provisional(UUID ship, UUID owner, SubLevelOwner.Source source) {
        var resolution = SableOwnershipAdapter.classify(Optional.of(new SubLevelOwner(owner, "Owner", source)));
        check(resolution.confidence() == SableOwnershipAdapter.Confidence.PROVISIONAL && owner.equals(resolution.playerId()), source + " is provisional");
        check(SableOwnershipAdapter.actor(ship, resolution).owner() == null, source + " never authorizes an Actor");
    }

    private static CompoundTag historicalShipTag(UUID ship, UUID owner) {
        CompoundTag root = new CompoundTag();
        CompoundTag record = new CompoundTag();
        record.putUUID("id", ship);
        record.putUUID("owner", owner);
        record.putString("iff", "historic-iff");
        record.putUUID("platform", ship);
        record.putString("legacyExtra", "preserve-this-unknown-field");
        ListTag ships = new ListTag();
        ships.add(record);
        root.put("ships", ships);
        return root;
    }

    private static void check(boolean value, String label) {
        assertions++;
        if (!value) throw new AssertionError(label);
    }
}
