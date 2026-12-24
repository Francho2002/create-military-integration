package local.cmi.core;

import java.util.UUID;
import dev.ryanhcode.sable.companion.math.Pose3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

public final class MountedBlockReferenceRegression {
    private MountedBlockReferenceRegression() {}

    public static void main(String[] args) {
        ResourceLocation dimension = ResourceLocation.parse("minecraft:overworld");
        BlockPos worldPos = new BlockPos(-16, 72, 33);
        MountedBlockReference world = MountedBlockReference.world(dimension, worldPos);
        check(world.equals(MountedBlockReference.load(world.save()).orElseThrow()), "WORLD reference round trip");
        check(!world.save().hasUUID("ship"), "WORLD reference has no ship UUID");

        UUID ship = UUID.fromString("bb2c28f7-a8f5-4be9-8d16-b647f4450c1d");
        BlockPos local = new BlockPos(17, 80, 34);
        MountedBlockReference sable = MountedBlockReference.sable(dimension, ship, local);
        check(sable.equals(MountedBlockReference.load(sable.save()).orElseThrow()), "SABLE reference round trip");
        MountedBlockReference otherShipSamePosition = MountedBlockReference.sable(dimension,
                UUID.fromString("e5b087ab-c1e0-4ff2-b8e0-b33c08d9fed3"), local);
        check(!sable.equals(otherShipSamePosition), "same local position on different ships is a different reference");
        check(MountedBlockReference.load(new CompoundTag()).isEmpty(), "empty reference rejected");

        UUID componentId = UUID.fromString("29cc6718-8b13-4233-9b5e-75a0e5ca76e0");
        UUID ownerId = UUID.fromString("03f8887d-86d8-40f0-ad11-6d4ec32c3fcb");
        ResourceLocation family = ResourceLocation.parse("cmi:warium_radar_spear_hardpoint");
        MountedComponentIdentity.Identity identity = new MountedComponentIdentity.Identity(componentId, dimension, family);
        MountedBlockReference boundSable = MountedBlockReference.sable(dimension, ship, local, identity, ownerId);
        check(boundSable.hasBoundSableIdentity() && boundSable.equals(MountedBlockReference.load(boundSable.save()).orElseThrow()),
                "Sable identity and owner persist in the typed reference");
        check(!boundSable.equals(MountedBlockReference.sable(dimension, ship, local.offset(1, 0, 0), identity, ownerId)),
                "component identity is bound to its exact local reference position");
        check(boundSable.boundOwnerMatches(ownerId) && !boundSable.boundOwnerMatches(UUID.randomUUID()),
                "a changed Cleanup owner invalidates the bound reference");
        check(!sable.hasBoundSableIdentity() && !sable.boundOwnerMatches(ownerId),
                "legacy location reference remains non-authoritative");

        CompoundTag identityData = new CompoundTag();
        identityData.putString("unrelated", "preserved");
        MountedComponentIdentity.PlacementFacts validPlacement = new MountedComponentIdentity.PlacementFacts(
                true, true, true, true, true, true);
        check(MountedComponentIdentity.capture(identityData, componentId, dimension, family, validPlacement),
                "committed authenticated placement records component identity");
        check("preserved".equals(identityData.getString("unrelated")), "identity capture preserves unrelated persistent fields");
        MountedComponentIdentity.Identity readIdentity = MountedComponentIdentity.read(identityData, dimension, family).orElseThrow();
        check(identity.equals(readIdentity), "versioned identity round trips with actual dimension and component family");
        CompoundTag fullSerializedNbt = new CompoundTag();
        fullSerializedNbt.putString("id", "wariumce:radar_spear_hardpoint");
        fullSerializedNbt.putInt("x", 12);
        fullSerializedNbt.putInt("y", 70);
        fullSerializedNbt.putInt("z", 8);
        fullSerializedNbt.put("NeoForgeData", identityData.copy());
        check(MountedComponentIdentity.read(fullSerializedNbt, dimension, family).isEmpty() &&
                        MountedComponentIdentity.read(fullSerializedNbt.getCompound("NeoForgeData"), dimension, family)
                                .map(identity::equals).orElse(false),
                "full BlockEntity NBT keeps identity nested in NeoForgeData and root fields grant nothing");
        check(!identity.equals(new MountedComponentIdentity.Identity(UUID.randomUUID(), dimension, family)),
                "replacement at the same coordinate has a distinct component identity");
        check(MountedComponentIdentity.read(identityData, ResourceLocation.parse("minecraft:the_nether"), family).isEmpty(),
                "identity cannot cross dimensions");
        check(MountedComponentIdentity.read(identityData, dimension, ResourceLocation.parse("create:radar" )).isEmpty(),
                "identity cannot cross component families");

        CompoundTag copiedIdentityData = identityData.copy();
        UUID replacementId = UUID.fromString("42e30c63-0ff4-4319-87e3-aed232929c79");
        check(MountedComponentIdentity.invalidate(copiedIdentityData) &&
                        MountedComponentIdentity.read(copiedIdentityData, dimension, family).isEmpty(),
                "a placement attempt revokes copied identity before final confirmation");
        check("preserved".equals(copiedIdentityData.getString("unrelated")),
                "replacement invalidation preserves unrelated persistent fields");
        copiedIdentityData.putUUID("cmiOwner", ownerId);
        check(MountedComponentIdentity.revoked(copiedIdentityData) &&
                        !LandComponentOwnership.resolveWorld(true, false, null, "", copiedIdentityData).confirmed(),
                "an unconfirmed copied placement cannot use retained land ownership");
        check(MountedComponentIdentity.capture(copiedIdentityData, replacementId, dimension, family, validPlacement),
                "a newly accepted placement rotates copied identity metadata");
        check(MountedComponentIdentity.read(copiedIdentityData, dimension, family).orElseThrow().id().equals(replacementId),
                "placement replacement invalidates the prior component id");
        check(!MountedComponentIdentity.revoked(copiedIdentityData), "a committed fresh identity clears provisional revocation");
        CompoundTag malformedRevocation = identityData.copy();
        malformedRevocation.putBoolean(MountedComponentIdentity.REVOKED_KEY, false);
        check(MountedComponentIdentity.read(malformedRevocation, dimension, family).isEmpty(),
                "a present revocation marker cannot be overridden by a false or malformed value");

        CompoundTag rejectedPlacementData = identityData.copy();
        check(!MountedComponentIdentity.capture(rejectedPlacementData, replacementId, dimension, family,
                        new MountedComponentIdentity.PlacementFacts(true, true, false, true, true, true)) &&
                        identity.equals(MountedComponentIdentity.read(rejectedPlacementData, dimension, family).orElseThrow()),
                "cancelled placement neither writes nor erases a prior component identity");
        check(!MountedComponentIdentity.capture(new CompoundTag(), replacementId, dimension, family,
                        new MountedComponentIdentity.PlacementFacts(true, false, true, true, true, true)),
                "unauthenticated placement cannot create identity");
        check(!MountedComponentIdentity.capture(new CompoundTag(), replacementId, dimension, family,
                        new MountedComponentIdentity.PlacementFacts(true, true, true, false, true, true)),
                "replaced or stale placement instance cannot create identity");
        CompoundTag cancelledReplacement = identityData.copy();
        MountedComponentIdentity.invalidate(cancelledReplacement);
        check(!MountedComponentIdentity.capture(cancelledReplacement, replacementId, dimension, family,
                        new MountedComponentIdentity.PlacementFacts(true, true, false, true, true, true)) &&
                        MountedComponentIdentity.read(cancelledReplacement, dimension, family).isEmpty(),
                "cancelled replacement stays without a copied or newly minted identity");

        CompoundTag incomplete = identityData.copy();
        incomplete.remove(MountedComponentIdentity.FAMILY_KEY);
        check(MountedComponentIdentity.read(incomplete, dimension, family).isEmpty(), "partial persistent identity rejected");
        CompoundTag unknownVersion = identityData.copy();
        unknownVersion.putInt(MountedComponentIdentity.VERSION_KEY, MountedComponentIdentity.VERSION + 1);
        check(MountedComponentIdentity.read(unknownVersion, dimension, family).isEmpty(), "unknown identity version rejected");
        CompoundTag malformed = identityData.copy();
        malformed.putString(MountedComponentIdentity.DIMENSION_KEY, "not a dimension");
        check(MountedComponentIdentity.read(malformed, dimension, family).isEmpty(), "malformed identity rejected");

        CompoundTag partialReference = boundSable.save();
        partialReference.remove("ownerIdentity");
        check(MountedBlockReference.load(partialReference).isEmpty(), "partial reference binding rejected");
        CompoundTag worldWithIdentity = world.save();
        worldWithIdentity.putUUID("componentIdentity", componentId);
        check(MountedBlockReference.load(worldWithIdentity).isEmpty(), "partial WORLD reference identity is rejected");
        MountedBlockReference boundWorld = MountedBlockReference.world(dimension, worldPos, identity, ownerId);
        check(boundWorld.hasBoundComponentIdentity() && !boundWorld.hasBoundSableIdentity() &&
                        boundWorld.equals(MountedBlockReference.load(boundWorld.save()).orElseThrow()) &&
                        boundWorld.boundOwnerMatches(ownerId) && !boundWorld.boundOwnerMatches(UUID.randomUUID()),
                "land references persist component and owner identity without a Sable UUID");
        MountedBlockReference replacedWorld = MountedBlockReference.world(dimension, worldPos,
                new MountedComponentIdentity.Identity(replacementId, dimension, family), ownerId);
        check(!boundWorld.equals(replacedWorld), "same-coordinate land replacement revokes the prior reference");
        CompoundTag copiedWorldData = identityData.copy();
        check(MountedComponentIdentity.invalidate(copiedWorldData) &&
                        MountedComponentIdentity.read(copiedWorldData, dimension, family).isEmpty() &&
                        MountedComponentIdentity.capture(copiedWorldData, replacementId, dimension, family, validPlacement) &&
                        !MountedComponentIdentity.read(copiedWorldData, dimension, family).orElseThrow().equals(identity),
                "accepted placement rotates copied land identity and revokes old associations");

        check(MountedComponentIdentity.familyForType(com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity.class,
                        ResourceLocation.parse("wariumce:loaded_hardpoint" )).equals(family) &&
                MountedComponentIdentity.familyForType(com.wariumce.block.entity.EmptyMissileHardpointBlockEntity.class,
                        ResourceLocation.parse("wariumce:empty_hardpoint" )).equals(family),
                "audited Warium loaded/empty transition preserves only its shared component family");
        check(!MountedComponentIdentity.familyForType(String.class, ResourceLocation.parse("test:unknown_component")).equals(family),
                "unrecognized component types do not inherit the Warium transition family");

        CompoundTag missingShip = sable.save();
        missingShip.remove("ship");
        check(MountedBlockReference.load(missingShip).isEmpty(), "SABLE reference without ship UUID rejected");
        CompoundTag worldWithShip = world.save();
        worldWithShip.putUUID("ship", ship);
        check(MountedBlockReference.load(worldWithShip).isEmpty(), "WORLD reference with ship UUID rejected");
        CompoundTag unknownSpace = world.save();
        unknownSpace.putString("space", "PLOT");
        check(MountedBlockReference.load(unknownSpace).isEmpty(), "unknown reference space rejected");

        BlockPos stored = MountedBlockReference.storedBlockPosition(local, new ChunkPos(129, -50), -64, 320);
        check(new BlockPos(2065, 80, -798).equals(stored), "local X/Z map through the selected plot chunk; Y is preserved");
        check(local.equals(MountedBlockReference.localPositionFromStored(new ChunkPos(local), stored, -64, 320)) &&
                        stored.equals(MountedBlockReference.storedBlockPosition(
                                MountedBlockReference.localPositionFromStored(new ChunkPos(local), stored, -64, 320),
                                new ChunkPos(stored), -64, 320)),
                "loaded Sable endpoints invert the stored plot chunk and round-trip without changing block identity");
        check(MountedBlockReference.localPositionFromStored(new ChunkPos(Integer.MAX_VALUE, 0), stored, -64, 320) == null &&
                        MountedBlockReference.localPositionFromStored(new ChunkPos(1, 1), stored, 320, 321) == null,
                "inverse plot mapping rejects overflow and invalid build height");
        check(MountedBlockReference.storedBlockPosition(new BlockPos(-1, 80, 0), new ChunkPos(129, -50), -64, 320) == null,
                "negative plot-local X rejected");
        check(MountedBlockReference.storedBlockPosition(new BlockPos(1, 320, 0), new ChunkPos(129, -50), -64, 320) == null,
                "out-of-build-height plot-local Y rejected");
        check(MountedBlockReference.storedBlockPosition(local, new ChunkPos(Integer.MAX_VALUE, 0), -64, 320) == null,
                "overflowing stored coordinate rejected");

        check(new BlockPos(2065, 80, -798).equals(stored), "regression uses the distinct stored plot coordinate");
        Quaterniond rotation = new Quaterniond().rotationY(0.61);
        Pose3d firstPose = new Pose3d(new Vector3d(13.25, -7.5, 41.75), rotation,
                new Vector3d(0, 0, 0), new Vector3d(1, 1, 1));
        Vec3 storedCenter = Vec3.atCenterOf(stored);
        Vec3 localCenter = Vec3.atCenterOf(local);
        Vec3 expectedWorldCenter = firstPose.transformPosition(storedCenter);
        Vec3 wronglyTransformedLocal = firstPose.transformPosition(localCenter);
        Vec3 firstWorldCenter = MountedBlockReference.worldCenterFromStoredPlotPosition(firstPose, stored);
        check(firstWorldCenter != null && firstWorldCenter.distanceToSqr(expectedWorldCenter) < 1.0e-12,
                "logical pose transforms the stored plot block center");
        Vec3 offsetPoint = storedCenter.add(0.25, 1.5, -0.75);
        Vec3 expectedPoint = firstPose.transformPosition(offsetPoint);
        Vec3 worldPoint = MountedBlockReference.worldPointFromStoredPlotPosition(firstPose, offsetPoint);
        check(worldPoint != null && worldPoint.distanceToSqr(expectedPoint) < 1.0e-12,
                "shared physical-point contract transforms stored coordinates through Sable's live pose");
        Vec3 storedDirection = new Vec3(0.0, 0.0, 1.0);
        Vec3 expectedDirection = firstPose.transformNormal(storedDirection).normalize();
        Vec3 worldDirection = MountedBlockReference.worldDirectionFromStoredPlotDirection(firstPose, storedDirection);
        check(worldDirection != null && worldDirection.distanceToSqr(expectedDirection) < 1.0e-12,
                "shared direction contract reuses Sable pose orientation and returns a unit vector");
        check(MountedBlockReference.worldPointFromStoredPlotPosition(firstPose,
                        new Vec3(Double.NaN, 0.0, 0.0)) == null &&
                        MountedBlockReference.worldDirectionFromStoredPlotDirection(firstPose, Vec3.ZERO) == null,
                "non-finite points and degenerate directions fail closed");
        check(firstWorldCenter.distanceToSqr(wronglyTransformedLocal) > 1_000_000.0,
                "large plot offset is not hidden by transforming the CMI-local reference");
        Vec3 roundTrippedPlotCenter = firstPose.transformPositionInverse(firstWorldCenter);
        check(roundTrippedPlotCenter.distanceToSqr(storedCenter) < 1.0e-12,
                "world-to-plot inverse returns to the stored plot frame");
        check(roundTrippedPlotCenter.distanceToSqr(localCenter) > 1_000_000.0,
                "world-to-plot inverse does not return to the CMI-local frame");

        firstPose.position().add(10, 0, 0);
        Vec3 movedWorldCenter = MountedBlockReference.worldCenterFromStoredPlotPosition(firstPose, stored);
        check(movedWorldCenter != null && Math.abs((movedWorldCenter.x - firstWorldCenter.x) - 10.0) < 1.0e-9,
                "world center uses the changed live Sable pose and stable stored plot position");
        System.out.println("MountedBlockReference regression checks passed");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
