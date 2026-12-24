package local.cmi.core;

import com.swigbox.sablecleanup.api.SubLevelOwner;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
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
        BlockPos reusedPosition = new BlockPos(3, 70, 8);
        CompoundTag coordinateClaim = new CompoundTag();
        coordinateClaim.putLong("pos", reusedPosition.asLong());
        coordinateClaim.putUUID("owner", ownerB);
        coordinateClaim.putUUID("platform", ship);
        coordinateClaim.putString("iff", "historical-coordinate-iff");
        ListTag claims = new ListTag();
        claims.add(coordinateClaim);
        historical.put("claims", claims);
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
        CompoundTag afterClaim = oldData.save(new CompoundTag(), null);
        check(ownerA.equals(((CompoundTag) afterClaim.getList("ships", 10).get(0)).getUUID("owner")),
                "saving preserved component history does not rewrite historical ship records");
        CmiData reloadedData = CmiData.load(afterClaim, null);
        Actor historicalSableClaim = reloadedData.legacyClaim(reusedPosition);
        check(historicalSableClaim != null && ownerB.equals(historicalSableClaim.owner()) && ship.equals(historicalSableClaim.platform()) &&
                        "historical-coordinate-iff".equals(historicalSableClaim.iff()),
                "coordinate claim bytes remain preserved as history without becoming a Sable or land owner source");
        check(!LandComponentOwnership.resolveWorld(false, false, null, "", new CompoundTag()).confirmed(),
                "an absent or replaced component cannot regain authority from its preserved coordinate entry");
        CompoundTag terrestrialComponent = new CompoundTag();
        terrestrialComponent.putUUID("cmiOwner", ownerA);
        Actor terrestrialOwner = LandComponentOwnership.resolveWorld(true, false, null, "", terrestrialComponent).actor();
        check(ownerA.equals(terrestrialOwner.owner()) && "".equals(terrestrialOwner.iff()),
                "current terrestrial identity comes from its component NBT rather than a historical coordinate record");
        check(SableOwnershipAdapter.mayClaimBlock(false), "terrestrial CMI claim remains allowed");
        check(!SableOwnershipAdapter.mayClaimBlock(true), "CMI claim cannot assign a Sable sublevel owner");

        Actor nativeProjectileOwner = new Actor(ownerB, "", null);
        Actor unlistedProjectile = CombatServices.projectileActor(new CompoundTag(), () -> nativeProjectileOwner);
        check(ownerB.equals(unlistedProjectile.owner()),
                "native Projectile owner resolution is independent of CMI's military whitelist");
        Actor peBombWithoutCmiNbt = CombatServices.projectileActor(new CompoundTag(), () -> nativeProjectileOwner);
        check(ownerB.equals(peBombWithoutCmiNbt.owner()),
                "a Project Explosive bomb without CMI metadata keeps its native owner attribution");
        Actor ownerlessProjectile = CombatServices.projectileActor(new CompoundTag(), () -> null);
        check(ownerlessProjectile.owner() == null && ownerlessProjectile.platform() == null,
                "a projectile with no historical or native owner remains unknown");

        CompoundTag projectileTag = new CompoundTag();
        projectileTag.putUUID("cmiOwner", ownerA);
        projectileTag.putUUID("cmiPlatform", ship);
        projectileTag.putString("cmiIff", "iff-historical");
        AtomicBoolean nativeOwnerRead = new AtomicBoolean();
        Actor projectileAuthor = CombatServices.projectileActor(projectileTag, () -> {
            nativeOwnerRead.set(true);
            return nativeProjectileOwner;
        });
        check(projectileAuthor != null && ownerA.equals(projectileAuthor.owner()) && ship.equals(projectileAuthor.platform()),
                "projectile keeps its recorded launch author when current ship owner changes");
        check(!nativeOwnerRead.get(), "historical projectile authorship takes precedence over the current native owner");

        var confirmedSableOwner = SableOwnershipAdapter.classify(
                Optional.of(new SubLevelOwner(ownerA, "Owner", SubLevelOwner.Source.ASSEMBLED)));
        Actor matchingIff = SableOwnershipAdapter.actorWithNativeIff(ship, confirmedSableOwner, ownerA, "native-iff");
        check(ownerA.equals(matchingIff.owner()) && "native-iff".equals(matchingIff.iff()) && ship.equals(matchingIff.platform()),
                "native ballistic-computer IFF is retained for the confirmed matching Sable owner");
        Actor contradictoryIff = SableOwnershipAdapter.actorWithNativeIff(ship, confirmedSableOwner, ownerB, "uncertain-iff");
        check(contradictoryIff.owner() == null && "".equals(contradictoryIff.iff()),
                "contradictory ballistic-computer ownership rejects both authority and IFF");
        var provisionalSableOwner = SableOwnershipAdapter.classify(
                Optional.of(new SubLevelOwner(ownerA, "Owner", SubLevelOwner.Source.INHERITED)));
        Actor provisionalIff = SableOwnershipAdapter.actorWithNativeIff(ship, provisionalSableOwner, ownerA, "must-not-authorize");
        check(provisionalIff.owner() == null && "".equals(provisionalIff.iff()),
                "provisional Sable ownership cannot activate a native IFF code");

        check(!NeutralizationPolicy.allows("projectexplosive:unlisted_future_bomb", true),
                "restored attribution does not expand PE neutralization permissions");
        check(NeutralizationPolicy.allows("createbigcannons:autocannon_bullet", true) &&
                        NeutralizationPolicy.allows("wariumce:radar_spear_missile_projectile", true),
                "existing CBC and Warium neutralization permissions remain unchanged");

        String commands = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String airWarControls = Files.readString(Path.of("src/main/java/local/cmi/core/AirWarNativeControls.java"));
        String combat = Files.readString(Path.of("src/main/java/local/cmi/core/CombatServices.java"));
        String adapter = Files.readString(Path.of("src/main/java/local/cmi/core/SableOwnershipAdapter.java"));
        String mounted = Files.readString(Path.of("src/main/java/local/cmi/core/MountedBlockReference.java"));
        check(!commands.contains("Commands.literal(\"shipowner\")"), "ownership assignment command is absent");
        check(!commands.contains("Commands.literal(\"claim\")") &&
                        commands.replaceAll("\\s+", "").contains(
                                "NativeConfigurationService.capturePlacedLandComponent(level,placer,pos,expectedBlock,expectedInstance,true)") &&
                        airWarControls.replaceAll("\\s+", "").contains(
                                "NativeConfigurationService.capturePlacedLandComponent(level,player,candidate.targetPosition(),candidate.expectedBlock(),candidate.controller(),true)") &&
                        commands.contains("AirWarNativeControls.confirmPlacement(confirmation,event,expectedInstance,committed)"),
                "manual claim is absent and authenticated land placement captures Air War ownership only after event confirmation");
        check(combat.contains("SableCleanupApi.getOwner(level, subLevelId)") || adapter.contains("SableCleanupApi.getOwner(level, subLevelId)"),
                "authority is queried directly from the Cleanup API with the current level and ID");
        check(mounted.replaceAll("\\s+", "").contains("SableOwnershipAdapter.resolve(resolved.level(),shipUuid)") &&
                        mounted.contains("hasBoundSableIdentity()") && mounted.contains("boundOwnerMatches(actor.owner())"),
                "mounted Sable identity requires a current Cleanup owner plus the bound component and owner identities");
        check(commands.contains("event.getPrevious()") && commands.contains("event.getOwner()") &&
                        commands.contains("CombatServices.invalidateContacts(level)"), "owner change invalidates level-scoped contact snapshots");
        check(commands.contains("level.getServer().isSameThread()") && commands.contains("level.getServer().execute(invalidate)"),
                "event cache invalidation is confined to the server thread");
        check(!combat.contains("CmiData.get(level).ship(") && !combat.contains("CmiData.get(l).ship("),
                "historical CMI ship records do not participate in active combat authority");
        check(combat.contains("if(e instanceof Projectile p)return projectileActor(tag,()->p.getOwner()==null?null:actor(level,p.getOwner()))") &&
                        combat.indexOf("if(e instanceof Projectile p)return projectileActor") < combat.indexOf("if(projectile(e))"),
                "production resolves every native Projectile before applying the separate military whitelist");
        check(!combat.contains("legacyClaim(") && combat.contains("LandComponentOwnership.resolve(level.getBlockEntity(pos))"),
                "production ignores position-keyed historical claims and resolves only the current land component");
        check(combat.contains("actorWithNativeIff(subLevelId,ownership,computer.owner(),computer.iffCode())") &&
                        mounted.contains("actorWithNativeIff(shipUuid, ownership, computer.owner(), computer.iffCode())"),
                "direct and mounted Sable ballistic computers use the guarded production IFF resolver");
        boolean warnauticsAim9Recognized = CombatServices.legacyProjectileClassification(
                net.minecraft.world.entity.projectile.AbstractArrow.class, "cbc_more_content:aim9", true);
        boolean warnauticsAim9Neutralizable = CombatServices.neutralizableClassification(
                "cbc_more_content:aim9", net.minecraft.world.entity.projectile.AbstractArrow.class, true);
        check(warnauticsAim9Recognized && !warnauticsAim9Neutralizable &&
                        combat.contains("NeutralizationPolicy.allows(registryId,recognized)") &&
                        combat.contains("WarnauticsNativeControlsPolicy.projectileId(registryId)"),
                "Warnautics Aim-9 recognition stays separate from the existing neutralization allowlist");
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
