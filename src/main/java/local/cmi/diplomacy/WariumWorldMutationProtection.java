package local.cmi.diplomacy;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import local.cmi.core.Actor;
import local.cmi.core.CombatServices;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** Operation-scoped guards for exact Warium procedure callsites; never hooks Level globally. */
public final class WariumWorldMutationProtection {
    static final int MAX_MUTATIONS = 12_000;
    static final int MAX_TERRITORY_CHUNKS = 256;
    private static final ThreadLocal<Deque<Scope>> SCOPES = ThreadLocal.withInitial(ArrayDeque::new);

    private WariumWorldMutationProtection() {}

    /** Wrap a verified Warium procedure. Nested procedures on the same level share only this operation's budget. */
    public static void runOperation(LevelAccessor world, Runnable action) {
        runOperation(world, null, false, action);
    }

    /** Used only where the exact Warium caller passes the projectile that caused the hit. */
    public static void runSourceOperation(LevelAccessor world, Entity source, Runnable action) {
        runOperation(world, source, true, action);
    }

    private static void runOperation(LevelAccessor world, Entity source, boolean sourceIsAuthor,
                                     Runnable action) {
        if (action == null) return;
        Deque<Scope> stack = SCOPES.get();
        Scope parent = stack.peek();
        ServerLevel level = world instanceof ServerLevel server ? server : null;
        Scope scope = parent != null && parent.level == level ? parent : new Scope(level);
        Actor previousAuthor = scope.author;
        Entity previousSource = scope.source;
        if (sourceIsAuthor) {
            scope.source = source;
            scope.author = confirmedAuthor(level, source);
        }
        stack.push(scope);
        try {
            action.run();
        } finally {
            if (!stack.isEmpty() && stack.peek() == scope) stack.pop();
            else stack.remove(scope);
            if (sourceIsAuthor) {
                scope.author = previousAuthor;
                scope.source = previousSource;
            }
            if (stack.isEmpty()) SCOPES.remove();
        }
    }

    /** Scope only the synchronous event dispatch from an exact Level.explode call in a Warium procedure. */
    public static Explosion runNativeExplosion(Level level, Entity source, double x, double y, double z,
            float radius, Supplier<Explosion> action) {
        if (level == null || action == null) return null;
        Deque<Scope> stack = SCOPES.get();
        Scope parent = stack.peek();
        ServerLevel server = level instanceof ServerLevel value ? value : null;
        Scope scope = parent != null && parent.level == server ? parent : new Scope(server);
        Actor previousAuthor = scope.author;
        Entity previousSource = scope.source;
        ExplosionCall previousExplosionCall = scope.explosionCall;
        if (source != null) {
            Actor directAuthor = confirmedAuthor(server, source);
            if (directAuthor == null || scope.author != null &&
                    !scope.author.owner().equals(directAuthor.owner())) scope.author = null;
            else scope.author = directAuthor;
            scope.source = source;
        }
        scope.explosionCall = new ExplosionCall(source, x, y, z, radius);
        scope.explosionDepth++;
        stack.push(scope);
        try {
            return action.get();
        } finally {
            scope.explosionDepth--;
            scope.explosionCall = previousExplosionCall;
            if (!stack.isEmpty() && stack.peek() == scope) stack.pop();
            else stack.remove(scope);
            if (source != null) {
                scope.author = previousAuthor;
                scope.source = previousSource;
            }
            if (stack.isEmpty()) SCOPES.remove();
        }
    }

    /** True only while a null-source explosion is synchronously inside a verified Warium Level.explode call. */
    public static boolean isCurrentWariumExplosion(ServerLevel level, Explosion explosion) {
        Scope scope = current(level);
        return scope != null && scope.explosionDepth > 0 && level.getServer() != null &&
                level.getServer().isSameThread() && scope.explosionCall != null &&
                scope.explosionCall.matches(explosion);
    }

    public static Actor currentExplosionAuthor(ServerLevel level, Explosion explosion) {
        Scope scope = isCurrentWariumExplosion(level, explosion) ? current(level) : null;
        return scope == null ? null : scope.author;
    }

    static boolean matchesExplosionCall(Entity callSource, double x, double y, double z, float radius,
            Entity eventSource, net.minecraft.world.phys.Vec3 center, float eventRadius) {
        return center != null && eventSource == callSource && Double.compare(center.x, x) == 0 &&
                Double.compare(center.y, y) == 0 && Double.compare(center.z, z) == 0 &&
                Float.compare(eventRadius, radius) == 0;
    }

    /** Called only by mixins on audited Warium setBlock/destroyBlock instructions. */
    public static boolean allowWorldMutation(LevelAccessor world, BlockPos position) {
        Deque<Scope> stack = SCOPES.get();
        Scope scope = stack.peek();
        boolean temporary = scope == null || !(world instanceof ServerLevel level) || scope.level != level;
        if (temporary) {
            if (scope == null || scope.level != (world instanceof ServerLevel server ? server : null)) {
                scope = new Scope(world instanceof ServerLevel server ? server : null);
                stack.push(scope);
            } else scope = null;
        }
        Scope effective = scope != null ? scope : stack.peek();
        try {
            if (effective == null) return false;
            return effective.allow(world, position);
        } finally {
            if (temporary && scope != null && !stack.isEmpty() && stack.peek() == scope) {
                stack.pop();
                if (stack.isEmpty()) SCOPES.remove();
            }
        }
    }

    /** Production policy seam: unknown data, Sable plots, and exhausted operation budgets fail closed. */
    static boolean allowsMutation(FtbTerritoryAdapter.Territory territory, boolean serverThread,
            boolean physicalPositionValid, boolean chunkLoaded, boolean sableSublevel,
            boolean mineColoniesProtected, boolean budgetAvailable) {
        return serverThread && physicalPositionValid && chunkLoaded && !sableSublevel && budgetAvailable &&
                !FtbTerritoryAdapter.protectsNativeExplosion(territory, mineColoniesProtected);
    }

    static boolean budgetAvailable(int mutationCount, int distinctChunks, boolean chunkAlreadyCached) {
        return mutationCount < MAX_MUTATIONS &&
                (chunkAlreadyCached || distinctChunks < MAX_TERRITORY_CHUNKS);
    }

    static int activeScopeDepth() {
        Deque<Scope> stack = SCOPES.get();
        int depth = stack.size();
        if (depth == 0) SCOPES.remove();
        return depth;
    }

    private static Scope current(ServerLevel level) {
        Deque<Scope> stack = SCOPES.get();
        Scope scope = stack.peek();
        if (scope == null || scope.level != level) {
            if (stack.isEmpty()) SCOPES.remove();
            return null;
        }
        return scope;
    }

    private static Actor confirmedAuthor(ServerLevel level, Entity source) {
        if (level == null || source == null || source.level() != level || level.getServer() == null ||
                !level.getServer().isSameThread()) return null;
        return NativeExplosionProtection.confirmedAuthor(level, source);
    }

    private static final class Scope {
        private final ServerLevel level;
        private final Map<Long, FtbTerritoryAdapter.Territory> territories = new HashMap<>();
        private Actor author;
        private Entity source;
        private ExplosionCall explosionCall;
        private int mutationCount;
        private int explosionDepth;

        private Scope(ServerLevel level) {
            this.level = level;
        }

        private boolean allow(LevelAccessor world, BlockPos position) {
            mutationCount++;
            boolean thread = level != null && level.getServer() != null && level.getServer().isSameThread();
            boolean physical = thread && world == level && position != null &&
                    FtbTerritoryAdapter.validatedBlockPos(net.minecraft.world.phys.Vec3.atCenterOf(position),
                            level.getMinBuildHeight(), level.getMaxBuildHeight()) != null &&
                    level.getWorldBorder().isWithinBounds(position);
            boolean loaded = physical && level.hasChunkAt(position);
            if (!budgetAvailable(mutationCount - 1, territories.size(),
                    position != null && territories.containsKey(new ChunkPos(position).toLong()))) return false;
            if (!physical || !loaded) return false;
            try {
                if (CombatServices.sableSubLevelAt(level, position) != null) return false;
                long key = new ChunkPos(position).toLong();
                FtbTerritoryAdapter.Territory territory = territories.get(key);
                if (territory == null) {
                    if (territories.size() >= MAX_TERRITORY_CHUNKS) return false;
                    territory = FtbTerritoryAdapter.resolve(level, position, null);
                    territories.put(key, territory);
                }
                boolean colony = net.neoforged.fml.ModList.get().isLoaded("minecolonies") &&
                        com.minecolonies.api.colony.IColonyManager.getInstance()
                                .isCoordinateInAnyColony(level, position);
                return allowsMutation(territory, thread, physical, loaded, false, colony,
                        budgetAvailable(mutationCount - 1, territories.size(), true));
            } catch (RuntimeException unavailable) {
                return false;
            }
        }
    }

    private record ExplosionCall(Entity source, double x, double y, double z, float radius) {
        private boolean matches(Explosion explosion) {
            return explosion != null && matchesExplosionCall(source, x, y, z, radius,
                    explosion.getDirectSourceEntity(), explosion.center(), explosion.radius());
        }
    }
}
