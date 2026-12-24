package local.cmi.core;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** Stable location plus optional component/owner evidence for a block in a parent world or Sable plot. */
public record MountedBlockReference(Space space, ResourceLocation dimension, UUID shipUuid, BlockPos position,
                                   UUID componentIdentity, ResourceLocation componentFamily, UUID ownerIdentity) {
    public enum Space { WORLD, SABLE }

    public record Resolved(ServerLevel level, BlockPos requestedPosition, BlockPos storedPosition,
                           BlockEntity blockEntity, UUID shipUuid, Vec3 worldCenter) {}

    /** Source-compatible location-only constructor; legacy references remain non-authoritative for Sable. */
    public MountedBlockReference(Space space, ResourceLocation dimension, UUID shipUuid, BlockPos position) {
        this(space, dimension, shipUuid, position, null, null, null);
    }

    public MountedBlockReference {
        if (space == null || dimension == null || position == null) throw new IllegalArgumentException("missing reference field");
        if (space == Space.WORLD && shipUuid != null) throw new IllegalArgumentException("WORLD references cannot carry a ship UUID");
        if (space == Space.SABLE && shipUuid == null) throw new IllegalArgumentException("SABLE references require a ship UUID");
        boolean noComponentIdentity = componentIdentity == null && componentFamily == null && ownerIdentity == null;
        boolean fullComponentIdentity = componentIdentity != null && componentFamily != null && ownerIdentity != null;
        if (!noComponentIdentity && !fullComponentIdentity)
            throw new IllegalArgumentException("component identity, family and owner must be stored together");
        if (fullComponentIdentity && (new UUID(0L, 0L).equals(componentIdentity) ||
                new UUID(0L, 0L).equals(ownerIdentity)))
            throw new IllegalArgumentException("zero UUID is not valid mounted identity evidence");
        position = position.immutable();
    }

    public static MountedBlockReference world(ResourceLocation dimension, BlockPos position) {
        return new MountedBlockReference(Space.WORLD, dimension, null, position);
    }

    /** A persistent land reference requires the component's own identity and confirmed owner. */
    public static MountedBlockReference world(ResourceLocation dimension, BlockPos position,
                                               MountedComponentIdentity.Identity identity, UUID owner) {
        if (identity == null || !dimension.equals(identity.dimension()) || owner == null)
            throw new IllegalArgumentException("WORLD reference requires matching component identity and owner");
        return new MountedBlockReference(Space.WORLD, dimension, null, position,
                identity.id(), identity.family(), owner);
    }

    /** Distinguishes a loaded physical position from a plot storage coordinate without loading a chunk. */
    public static boolean isPhysicalWorldPosition(ServerLevel level, BlockPos position) {
        if (level == null || position == null || level.getServer() == null || !level.getServer().isSameThread() ||
                position.getY() < level.getMinBuildHeight() || position.getY() >= level.getMaxBuildHeight() ||
                !level.getWorldBorder().isWithinBounds(position)) return false;
        try {
            ChunkPos chunk = new ChunkPos(position);
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) return false;
            var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
            return container != null && container.getPlot(chunk) == null;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Sable X/Z coordinates start at the plot's minimum chunk; Y remains in the parent level's build range. */
    public static MountedBlockReference sable(ResourceLocation dimension, UUID shipUuid, BlockPos localPosition) {
        return new MountedBlockReference(Space.SABLE, dimension, shipUuid, localPosition);
    }

    public static MountedBlockReference sable(ResourceLocation dimension, UUID shipUuid, BlockPos localPosition,
                                              MountedComponentIdentity.Identity identity, UUID owner) {
        if (identity == null || !dimension.equals(identity.dimension()) || owner == null)
            throw new IllegalArgumentException("Sable reference requires matching component identity and owner");
        return new MountedBlockReference(Space.SABLE, dimension, shipUuid, localPosition,
                identity.id(), identity.family(), owner);
    }

    public boolean hasBoundSableIdentity() {
        return space == Space.SABLE && hasBoundComponentIdentity();
    }

    public boolean hasBoundComponentIdentity() {
        return componentIdentity != null && componentFamily != null && ownerIdentity != null;
    }

    public boolean boundOwnerMatches(UUID currentOwner) {
        return hasBoundComponentIdentity() && currentOwner != null && ownerIdentity.equals(currentOwner);
    }

    public boolean matchesCurrentComponent(BlockEntity component) {
        if (!hasBoundComponentIdentity()) return false;
        return MountedComponentIdentity.matches(component,
                new MountedComponentIdentity.Identity(componentIdentity, dimension, componentFamily));
    }

    /** Captures current loaded component identity and Cleanup ownership; it never creates missing metadata. */
    public static Optional<MountedBlockReference> currentSableComponent(ServerLevel parent, UUID shipUuid,
                                                                        BlockPos localPosition) {
        if (parent == null || shipUuid == null || localPosition == null || parent.getServer() == null ||
                !parent.getServer().isSameThread()) return Optional.empty();
        MountedBlockReference location = sable(parent.dimension().location(), shipUuid, localPosition);
        Resolved resolved = location.resolveLocation(parent).orElse(null);
        if (resolved == null) return Optional.empty();
        try {
            Actor actor = sableActor(shipUuid, resolved);
            if (actor == null || actor.owner() == null || !CombatServices.identityConfirmed(resolved.level(), actor))
                return Optional.empty();
            MountedComponentIdentity.Identity identity = MountedComponentIdentity.read(resolved.blockEntity()).orElse(null);
            if (identity == null || !identity.dimension().equals(parent.dimension().location())) return Optional.empty();
            return Optional.of(sable(parent.dimension().location(), shipUuid, localPosition, identity, actor.owner()));
        } catch (RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    /** Builds a current reference from an already loaded parent-level BlockEntity without loading chunks. */
    public static Optional<MountedBlockReference> currentForLoadedComponent(ServerLevel parent, BlockEntity component) {
        if (parent == null || component == null || component.isRemoved() || component.getLevel() != parent ||
                parent.getServer() == null || !parent.getServer().isSameThread() ||
                !parent.hasChunkAt(component.getBlockPos()) || parent.getBlockEntity(component.getBlockPos()) != component)
            return Optional.empty();
        BlockPos stored = component.getBlockPos();
        try {
            UUID shipId = CombatServices.sableSubLevelAt(parent, stored);
            if (shipId == null) {
                MountedBlockReference world = world(parent.dimension().location(), stored);
                if (world.resolve(parent).filter(resolved -> resolved.blockEntity() == component).isEmpty())
                    return Optional.empty();
                var identity = MountedComponentIdentity.read(component).orElse(null);
                var ownership = LandComponentOwnership.resolve(component);
                if (identity != null && ownership.confirmed() && ownership.actor().owner() != null)
                    return Optional.of(world(parent.dimension().location(), stored, identity, ownership.actor().owner()));
                // Location-only references remain usable for immediate, separately authorized interactions.
                return Optional.of(world);
            }
            ServerSubLevelContainer container = ServerSubLevelContainer.getContainer(parent);
            if (container == null || !(container.getSubLevel(shipId) instanceof ServerSubLevel ship) || ship.isRemoved() ||
                    !shipId.equals(ship.getUniqueId()) || ship.getLevel() != parent || ship.getPlot() == null)
                return Optional.empty();
            LevelPlot plot = ship.getPlot();
            BlockPos local = localPositionFromStored(plot, stored, parent.getMinBuildHeight(), parent.getMaxBuildHeight());
            if (local == null) return Optional.empty();
            MountedBlockReference reference = currentSableComponent(parent, shipId, local).orElse(null);
            if (reference == null) return Optional.empty();
            return reference.resolve(parent).filter(resolved -> resolved.blockEntity() == component &&
                    resolved.storedPosition().equals(stored)).map(ignored -> reference);
        } catch (RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("space", space.name());
        tag.putString("dimension", dimension.toString());
        tag.putLong("position", position.asLong());
        if (shipUuid != null) tag.putUUID("ship", shipUuid);
        if (hasBoundComponentIdentity()) {
            tag.putUUID("componentIdentity", componentIdentity);
            tag.putString("componentFamily", componentFamily.toString());
            tag.putUUID("ownerIdentity", ownerIdentity);
        }
        return tag;
    }

    public static Optional<MountedBlockReference> load(CompoundTag tag) {
        if (tag == null || !tag.contains("space", Tag.TAG_STRING) || !tag.contains("dimension", Tag.TAG_STRING) ||
                !tag.contains("position", Tag.TAG_LONG)) return Optional.empty();
        ResourceLocation dimension;
        try { dimension = ResourceLocation.parse(tag.getString("dimension")); }
        catch (RuntimeException malformedDimension) { return Optional.empty(); }
        String value = tag.getString("space");
        boolean anyIdentity = tag.contains("componentIdentity") || tag.contains("componentFamily") || tag.contains("ownerIdentity");
        BlockPos position = BlockPos.of(tag.getLong("position"));
        boolean world = Space.WORLD.name().equals(value);
        if (world ? tag.contains("ship") : !Space.SABLE.name().equals(value) || !tag.hasUUID("ship"))
            return Optional.empty();
        if (!anyIdentity) return Optional.of(world ? world(dimension, position) : sable(dimension, tag.getUUID("ship"), position));
        if (!tag.hasUUID("componentIdentity") || !tag.hasUUID("ownerIdentity") ||
                !tag.contains("componentFamily", Tag.TAG_STRING)) return Optional.empty();
        try {
            ResourceLocation family = ResourceLocation.parse(tag.getString("componentFamily"));
            if (new UUID(0L, 0L).equals(tag.getUUID("componentIdentity")) ||
                    new UUID(0L, 0L).equals(tag.getUUID("ownerIdentity"))) return Optional.empty();
            return Optional.of(new MountedBlockReference(world ? Space.WORLD : Space.SABLE, dimension,
                    world ? null : tag.getUUID("ship"), position,
                    tag.getUUID("componentIdentity"), family, tag.getUUID("ownerIdentity")));
        } catch (RuntimeException malformedIdentity) {
            return Optional.empty();
        }
    }

    /** Resolves only already-loaded components. Bound references must match the current identity. */
    public Optional<Resolved> resolve(ServerLevel parent) {
        Optional<Resolved> resolved = resolveLocation(parent);
        if (resolved.isEmpty() || !hasBoundComponentIdentity()) return resolved;
        return matchesCurrentComponent(resolved.get().blockEntity()) ? resolved : Optional.empty();
    }

    /** Location lookup is available for inspection; it is not sufficient for administrative authority. */
    public Optional<Resolved> resolveLocation(ServerLevel parent) {
        if (parent == null || parent.getServer() == null || !parent.getServer().isSameThread()) return Optional.empty();
        ResourceKey<Level> dimensionKey = ResourceKey.create(Registries.DIMENSION, dimension);
        ServerLevel level = parent.getServer().getLevel(dimensionKey);
        if (level == null) return Optional.empty();
        try {
            return space == Space.WORLD ? resolveWorld(level) : resolveSable(level);
        } catch (RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    /** Bound references require the same current owner. Sable always requires confirmed Cleanup ownership. */
    public Actor actor(ServerLevel parent) {
        Optional<Resolved> resolved = resolve(parent);
        if (resolved.isEmpty()) return new Actor(null, "", space == Space.SABLE ? shipUuid : null);
        if (space == Space.WORLD) {
            Actor actor = CombatServices.actor(resolved.get().level(), resolved.get().storedPosition());
            return !hasBoundComponentIdentity() || boundOwnerMatches(actor.owner()) ? actor : new Actor(null, "", null);
        }
        if (!hasBoundSableIdentity() || !matchesCurrentComponent(resolved.get().blockEntity()))
            return new Actor(null, "", shipUuid);
        try {
            Actor actor = sableActor(shipUuid, resolved.get());
            return actor != null && boundOwnerMatches(actor.owner()) &&
                    CombatServices.identityConfirmed(resolved.get().level(), actor)
                    ? actor : new Actor(null, "", shipUuid);
        } catch (RuntimeException | LinkageError unavailable) {
            return new Actor(null, "", shipUuid);
        }
    }

    private static Actor sableActor(UUID shipUuid, Resolved resolved) {
        var ownership = SableOwnershipAdapter.resolve(resolved.level(), shipUuid);
        if (resolved.blockEntity() instanceof com.mrvew.firecontrol.block.BallisticComputerBlockEntity computer)
            return SableOwnershipAdapter.actorWithNativeIff(shipUuid, ownership, computer.owner(), computer.iffCode());
        return SableOwnershipAdapter.actor(shipUuid, ownership);
    }

    /** Transforms the center of a stored plot block through the ship's live pose; CMI-local coordinates must be translated first. */
    public static Vec3 worldCenterFromStoredPlotPosition(Pose3dc pose, BlockPos storedPlotPosition) {
        if (pose == null || storedPlotPosition == null) return null;
        return worldPointFromStoredPlotPosition(pose, Vec3.atCenterOf(storedPlotPosition));
    }

    /** Converts an already translated stored-plot point with Sable's live pose API. */
    public static Vec3 worldPointFromStoredPlotPosition(Pose3dc pose, Vec3 storedPlotPoint) {
        if (pose == null || !finite(storedPlotPoint)) return null;
        try {
            Vec3 world = pose.transformPosition(storedPlotPoint);
            return finite(world) ? world : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    /** Converts a stored-plot direction with Sable's live pose API; directions are normalized for consumers. */
    public static Vec3 worldDirectionFromStoredPlotDirection(Pose3dc pose, Vec3 storedPlotDirection) {
        if (pose == null || !finite(storedPlotDirection) || storedPlotDirection.lengthSqr() < 1.0e-12) return null;
        try {
            Vec3 world = pose.transformNormal(storedPlotDirection);
            if (!finite(world) || world.lengthSqr() < 1.0e-12) return null;
            Vec3 normalized = world.normalize();
            return finite(normalized) ? normalized : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    /** Converts X/Z plot-local coordinates through Sable's pinned chunk translation API. */
    public static BlockPos storedPlotPosition(LevelPlot plot, BlockPos localPosition, int minBuildHeight, int maxBuildHeight) {
        if (plot == null || localPosition == null || localPosition.getX() < 0 || localPosition.getZ() < 0 ||
                localPosition.getY() < minBuildHeight || localPosition.getY() >= maxBuildHeight) return null;
        ChunkPos localChunk = new ChunkPos(localPosition);
        ChunkPos globalChunk = plot.toGlobal(localChunk);
        if (!plot.contains(globalChunk)) return null;
        return storedBlockPosition(localPosition, globalChunk, minBuildHeight, maxBuildHeight);
    }

    public static BlockPos storedBlockPosition(BlockPos localPosition, ChunkPos globalChunk, int minBuildHeight, int maxBuildHeight) {
        if (localPosition == null || globalChunk == null || localPosition.getX() < 0 || localPosition.getZ() < 0 ||
                localPosition.getY() < minBuildHeight || localPosition.getY() >= maxBuildHeight) return null;
        long x = (long) globalChunk.x * 16L + Math.floorMod(localPosition.getX(), 16);
        long z = (long) globalChunk.z * 16L + Math.floorMod(localPosition.getZ(), 16);
        if (x < Integer.MIN_VALUE || x > Integer.MAX_VALUE || z < Integer.MIN_VALUE || z > Integer.MAX_VALUE) return null;
        return new BlockPos((int)x, localPosition.getY(), (int)z);
    }

    /** Inverse X/Z mapping for an already-resolved plot chunk; callers must validate plot membership and round-trip. */
    public static BlockPos localPositionFromStored(ChunkPos localChunk, BlockPos storedPosition,
                                                   int minBuildHeight, int maxBuildHeight) {
        if (localChunk == null || storedPosition == null || storedPosition.getY() < minBuildHeight ||
                storedPosition.getY() >= maxBuildHeight) return null;
        long x = (long)localChunk.x * 16L + Math.floorMod(storedPosition.getX(), 16);
        long z = (long)localChunk.z * 16L + Math.floorMod(storedPosition.getZ(), 16);
        if (x < 0 || x > Integer.MAX_VALUE || z < 0 || z > Integer.MAX_VALUE) return null;
        return new BlockPos((int)x, storedPosition.getY(), (int)z);
    }

    private static BlockPos localPositionFromStored(LevelPlot plot, BlockPos storedPosition,
                                                    int minBuildHeight, int maxBuildHeight) {
        if (plot == null || storedPosition == null) return null;
        ChunkPos storedChunk = new ChunkPos(storedPosition);
        if (!plot.contains(storedChunk)) return null;
        ChunkPos localChunk = plot.toLocal(storedChunk);
        if (localChunk == null || !storedChunk.equals(plot.toGlobal(localChunk))) return null;
        BlockPos local = localPositionFromStored(localChunk, storedPosition, minBuildHeight, maxBuildHeight);
        return local != null && storedPosition.equals(storedBlockPosition(local, storedChunk, minBuildHeight, maxBuildHeight))
                ? local : null;
    }

    private Optional<Resolved> resolveWorld(ServerLevel level) {
        if (!isPhysicalWorldPosition(level, position)) return Optional.empty();
        BlockEntity blockEntity = level.getBlockEntity(position);
        return validBlockEntity(level, position, blockEntity)
                ? Optional.of(new Resolved(level, position, position, blockEntity, null, Vec3.atCenterOf(position))) : Optional.empty();
    }

    private Optional<Resolved> resolveSable(ServerLevel level) {
        ServerSubLevelContainer container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
        if (container == null) return Optional.empty();
        if (!(container.getSubLevel(shipUuid) instanceof ServerSubLevel ship) || ship.isRemoved() ||
                !shipUuid.equals(ship.getUniqueId()) || ship.getLevel() != level) return Optional.empty();
        LevelPlot plot = ship.getPlot();
        BlockPos storedPosition = storedPlotPosition(plot, position, level.getMinBuildHeight(), level.getMaxBuildHeight());
        if (storedPosition == null) return Optional.empty();
        ChunkPos localChunk = new ChunkPos(position);
        LevelChunk chunk = plot.getChunk(localChunk);
        if (chunk == null || chunk.getLevel() != level || !storedPosition.equals(chunk.getPos().getBlockAt(position.getX() & 15, position.getY(), position.getZ() & 15)))
            return Optional.empty();
        BlockEntity blockEntity = chunk.getBlockEntity(storedPosition);
        Vec3 worldCenter = worldCenterFromStoredPlotPosition(ship.logicalPose(), storedPosition);
        return validBlockEntity(level, storedPosition, blockEntity) && worldCenter != null
                ? Optional.of(new Resolved(level, position, storedPosition, blockEntity, shipUuid, worldCenter)) : Optional.empty();
    }

    private static boolean validBlockEntity(ServerLevel level, BlockPos position, BlockEntity blockEntity) {
        return blockEntity != null && !blockEntity.isRemoved() && blockEntity.getLevel() == level && position.equals(blockEntity.getBlockPos());
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }
}
