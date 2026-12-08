package local.cmi.core;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import local.cmi.diplomacy.FtbDiplomacyAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Fresh conservative corridor check; indeterminate geometry fails closed. */
public final class TrajectorySafety {
    private static final int MAX_PATH_POINTS = 6_001;
    private static final int MAX_QUERY_UNITS = 12_000;

    private TrajectorySafety() {}

    /** Action-specific evidence required before the own-claim transit exception is considered. */
    public enum TransitAction { COMBAT, STRICT_COMBAT, NEUTRALIZATION }

    private record TransitContext(UUID effectiveTeamId) {}

    public static boolean clear(ServerLevel level, Actor actor, List<Vec3> path, double blastRadius) {
        return clear(level, actor, path, blastRadius, null);
    }

    public static boolean clear(ServerLevel level, Actor actor, List<Vec3> path,
                                double blastRadius, Entity ignored) {
        return clear(level, actor, path, blastRadius, ignored, null);
    }

    /** The second excluded entity is the already re-authorized CIWS target, never a category of entities. */
    public static boolean clear(ServerLevel level, Actor actor, List<Vec3> path, double blastRadius,
                                Entity ignored, Entity authorizedTarget) {
        return clearInternal(level, actor, path, blastRadius, ignored, authorizedTarget, null);
    }

    /**
     * Contextual transit for one currently authorized target. This permits only the actor's own
     * confirmed FTB claim in the corridor; it does not authorize collision, impact, block damage,
     * or projectile neutralization. Callers still perform their action-specific final check.
     */
    public static boolean clearForAuthorizedTransit(ServerLevel level, Actor actor, TargetId targetId,
            TransitAction action, List<Vec3> path, double blastRadius, Entity ignored, Entity exactTarget) {
        if (!currentTargetAuthorization(level, actor, targetId, action, exactTarget)) return false;
        UUID effectiveTeamId = FtbDiplomacyAdapter.effectiveTeamId(actor.owner());
        TransitContext transit = new TransitContext(effectiveTeamId);
        return clearInternal(level, actor, path, blastRadius, ignored, exactTarget, transit);
    }

    private static boolean clearInternal(ServerLevel level, Actor actor, List<Vec3> path,
            double blastRadius, Entity ignored, Entity authorizedTarget, TransitContext transit) {
        if (level == null || level.getServer() == null || !level.getServer().isSameThread() ||
                !validInput(actor, path, blastRadius)) return false;
        try {
            var container = SubLevelContainer.getContainer(level);
            if (container == null) return false;
            SafetyQueryBudget geometryBudget = new SafetyQueryBudget(MAX_QUERY_UNITS);
            SafetyQueryBudget entityBudget = new SafetyQueryBudget(MAX_QUERY_UNITS);
            SafetyQueryBudget sublevelBudget = new SafetyQueryBudget(MAX_QUERY_UNITS);
            ScopedSafetyQueries scoped = new ScopedSafetyQueries();
            for (int i = 1; i < path.size(); i++) {
                Vec3 from = path.get(i - 1), to = path.get(i);
                AABB corridor = new AABB(from, to).inflate(blastRadius + 0.5);
                if (!entitiesClear(level, actor, corridor, ignored, authorizedTarget, entityBudget)) return false;

                // Check every intersected world chunk, including corners of the corridor.
                int minX = (int) Math.floor(corridor.minX) >> 4;
                int maxX = (int) Math.floor(corridor.maxX) >> 4;
                int minZ = (int) Math.floor(corridor.minZ) >> 4;
                int maxZ = (int) Math.floor(corridor.maxZ) >> 4;
                for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
                    if (!geometryBudget.consume(1)) return false;
                    Vec3 p = new Vec3(x * 16.0 + 8, from.y, z * 16.0 + 8);
                    BlockPos block = BlockPos.containing(p);
                    if (transit == null) {
                        if (!scoped.isUnprotected(block, () -> level.hasChunkAt(block) &&
                                !CombatServices.isProtected(level, actor, p))) return false;
                    } else {
                        // FTB claims, MineColonies claims and IFF claim checks are chunk-scoped.
                        // Validate each sampled position, then reuse their combined result only
                        // for this chunk and this synchronous corridor operation.
                        if (block.getY() < level.getMinBuildHeight() || block.getY() >= level.getMaxBuildHeight() ||
                                !level.getWorldBorder().isWithinBounds(block) || !level.hasChunkAt(block)) return false;
                        if (!scoped.isTransitUnprotected(new net.minecraft.world.level.ChunkPos(block),
                                () -> !CombatServices.isProtectedForAuthorizedTransitChunk(level, actor, block,
                                        true, transit.effectiveTeamId()))) return false;
                    }
                }

                if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, CollisionContext.empty())).getType() != HitResult.Type.MISS) return false;
                AABB box = new AABB(from, to).inflate(blastRadius + 0.5 + 1.0e-6);
                var query = new BoundingBox3d(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
                for (var ship : container.queryIntersecting(query)) {
                    if (!sublevelBudget.consume(1)) return false;
                    if (ship.isRemoved()) continue;
                    if (ship.getLevel() != level) return false;
                    var plot = ship.getPlot();
                    if (plot == null || ship.logicalPose() == null) return false;
                    Vec3 a = ship.logicalPose().transformPositionInverse(from);
                    Vec3 b = ship.logicalPose().transformPositionInverse(to);
                    if (!finite(a) || !finite(b)) return false;
                    int divisions;
                    try {
                        divisions = PlotGeometryBounds.subdivisions(a.x, a.y, a.z, b.x, b.y, b.z);
                    } catch (IllegalArgumentException invalidGeometry) {
                        return false;
                    }
                    var contact = CombatServices.resolve(level, new TargetId(TargetId.Kind.SABLE, ship.getUniqueId()));
                    boolean enemy = contact.isPresent() && CombatServices.canEngageForTransit(level, actor, contact.get());
                    for (int segment = 0; segment < divisions; segment++) {
                        Vec3 start = a.lerp(b, (double) segment / divisions);
                        Vec3 end = a.lerp(b, (double) (segment + 1) / divisions);
                        PlotGeometryBounds bounds;
                        try {
                            bounds = PlotGeometryBounds.around(start.x, start.y, start.z,
                                    end.x, end.y, end.z, blastRadius);
                        } catch (IllegalArgumentException invalidGeometry) {
                            return false;
                        }
                        for (int x = bounds.x0(); x <= bounds.x1(); x++)
                            for (int y = bounds.y0(); y <= bounds.y1(); y++)
                                for (int z = bounds.z0(); z <= bounds.z1(); z++) {
                                    if (!geometryBudget.consume(1)) return false;
                                    BlockPos pos = new BlockPos(x, y, z);
                                    var chunkPos = new net.minecraft.world.level.ChunkPos(pos);
                                    // Plot coordinates occupy reserved chunks of the parent ServerLevel;
                                    // the plot holder is authoritative and may be absent while unloading.
                                    if (!plot.contains(chunkPos)) continue;
                                    var chunk = plot.getChunk(plot.toLocal(chunkPos));
                                    if (chunk == null || !level.hasChunkAt(pos)) return false;
                                    var shape = chunk.getBlockState(pos).getCollisionShape(ship.getLevel(), pos);
                                    for (var shapeBox : shape.toAabbs()) {
                                        boolean intersects = GeometryIntersection.intersects(
                                                shapeBox.move(pos).inflate(blastRadius + 0.5), a, b);
                                        if (PlotGeometryBounds.blocks(enemy, intersects)) return false;
                                    }
                                }
                    }
                    // Enemy solids may be penetrated; always inspect the rest of the path.
                }
            }
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static boolean currentTargetAuthorization(ServerLevel level, Actor actor, TargetId targetId,
            TransitAction action, Entity exactTarget) {
        if (level == null || actor == null || targetId == null || targetId.kind() == null ||
                targetId.uuid() == null || action == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !CombatServices.identityConfirmed(level, actor)) return false;
        try {
            Optional<MilitaryContact> current = CombatServices.resolve(level, targetId);
            if (current.isEmpty()) return false;
            if (targetId.kind() == TargetId.Kind.ENTITY) {
                Entity entity = level.getEntity(targetId.uuid());
                if (entity == null || entity != exactTarget || !entity.isAlive() || entity.level() != level ||
                        !entity.getUUID().equals(targetId.uuid())) return false;
            } else if (exactTarget != null) {
                return false;
            }
            return switch (action) {
                case COMBAT -> CombatServices.canEngage(level, actor, current.get());
                case STRICT_COMBAT -> targetId.kind() == TargetId.Kind.ENTITY &&
                        CombatServices.canEngageWithoutTerritorialDefense(level, actor, current.get());
                case NEUTRALIZATION -> targetId.kind() == TargetId.Kind.ENTITY &&
                        CombatServices.canNeutralize(level, actor, current.get());
            };
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Input contract shared with deterministic tests; it performs no world access. */
    static boolean validInput(Actor actor, List<Vec3> path, double blastRadius) {
        if (actor == null || actor.owner() == null || path == null ||
                !Double.isFinite(blastRadius) || blastRadius < 0 || blastRadius > 64 ||
                path.size() < 2 || path.size() > MAX_PATH_POINTS) return false;
        for (Vec3 point : path) if (!worldFinite(point)) return false;
        return true;
    }

    private static boolean entitiesClear(ServerLevel level, Actor actor, AABB bounds,
                                         Entity ignored, Entity authorizedTarget,
                                         SafetyQueryBudget budget) {
        for (Entity entity : level.getEntities((Entity) null, bounds)) {
            if (!budget.consume(1)) return false;
            if (entity == ignored || entity == authorizedTarget || !entity.isAlive()) continue;
            var contact = CombatServices.resolve(level, new TargetId(TargetId.Kind.ENTITY, entity.getUUID()));
            if (contact.isEmpty() || CombatServices.relation(level, actor, contact.get()) != Relation.ENEMY) return false;
        }
        return true;
    }

    private static boolean finite(Vec3 p) {
        return p != null && Double.isFinite(p.x) && Double.isFinite(p.y) && Double.isFinite(p.z);
    }

    private static boolean worldFinite(Vec3 p) {
        return finite(p) && Math.abs(p.x) < 30_000_000 && Math.abs(p.y) < 30_000_000 && Math.abs(p.z) < 30_000_000;
    }
}
