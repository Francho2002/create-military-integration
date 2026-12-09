package local.cmi.diplomacy;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import local.cmi.core.Actor;
import local.cmi.core.CombatServices;
import local.cmi.core.TargetId;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** Operation-scoped guards for exact Warium procedure callsites; never hooks Level globally. */
public final class WariumWorldMutationProtection {
    static final int MAX_MUTATIONS = 12_000;
    static final int MAX_TERRITORY_CHUNKS = 256;
    private static final ThreadLocal<Deque<Scope>> SCOPES = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<EffectContext>> EFFECT_CONTEXTS =
            ThreadLocal.withInitial(ArrayDeque::new);

    private WariumWorldMutationProtection() {}

    /** Wrap a verified Warium procedure. Nested procedures on the same level share only this operation's budget. */
    public static void runOperation(LevelAccessor world, Runnable action) {
        runOperation(world, null, false, action);
    }

    /** Used only where the exact Warium caller passes the projectile that caused the hit. */
    public static void runSourceOperation(LevelAccessor world, Entity source, Runnable action) {
        runOperation(world, source, true, action);
    }

    /**
     * Scopes one audited weapon-effect route. Only explicit source entities are considered for
     * authorship; absence or contradiction leaves the effect subject to the unknown-source policy.
     */
    public static void runEntityEffectOperation(LevelAccessor world, Entity[] sourceCandidates, Runnable action) {
        if (action == null) return;
        Deque<Scope> stack = SCOPES.get();
        ServerLevel level = world instanceof ServerLevel server ? server : null;
        Scope scope = operationScope(level, stack.peek());
        Actor author = confirmedEffectAuthor(level, sourceCandidates);
        Deque<EffectContext> effectContexts = EFFECT_CONTEXTS.get();
        EffectContext effectContext = new EffectContext(level, author);
        stack.push(scope);
        effectContexts.push(effectContext);
        try {
            action.run();
        } finally {
            popEffectContext(effectContexts, effectContext);
            popScope(stack, scope);
        }
    }

    /** Scope a verified coordinate-only secondary effect; it carries no inferred author. */
    public static void runUnattributedEntityEffectOperation(LevelAccessor world, Runnable action) {
        runEntityEffectOperation(world, null, action);
    }

    /** The shared Ember procedure is also used by flares and jet exhaust, which stay native. */
    public static boolean isMilitaryEmberSource(String registryId) {
        return "wariumce:ember_particle_projectile".equals(registryId) ||
                "wariumce:flame_thrower_ember".equals(registryId);
    }

    /** Revalidates a single target immediately before its direct effect is applied. */
    public static boolean allowEntityEffect(Entity target) {
        if (target == null) return false;
        if (target.level().isClientSide()) return true;

        Deque<EffectContext> effectContexts = EFFECT_CONTEXTS.get();
        EffectContext effectContext = effectContexts.peek();
        if (effectContext == null) {
            if (effectContexts.isEmpty()) EFFECT_CONTEXTS.remove();
            return true; // Unscoped callers of shared procedures retain their native behavior.
        }
        if (!(target.level() instanceof ServerLevel level) || effectContext.level != level ||
                level.getServer() == null || !level.getServer().isSameThread() || target.isRemoved() ||
                !target.isAlive() || target.level() != level || level.getEntity(target.getUUID()) != target) return false;

        BlockPos position = FtbTerritoryAdapter.validatedBlockPos(target.position(),
                level.getMinBuildHeight(), level.getMaxBuildHeight());
        if (position == null || !level.getWorldBorder().isWithinBounds(position) || !level.hasChunkAt(position))
            return false;

        try {
            // Sable sublevel coordinates are not physical FTB territory coordinates; Cycle 09 owns them.
            if (CombatServices.sableSubLevelAt(level, position) != null) return false;

            Actor author = effectContext.author;
            boolean sourceConfirmed = author != null && CombatServices.identityConfirmed(level, author);
            boolean targetResolvable = false;
            boolean combatAuthorized = false;
            boolean protectedForUnknownSource = true;
            if (sourceConfirmed) {
                var contact = CombatServices.resolve(level, new TargetId(TargetId.Kind.ENTITY, target.getUUID()));
                targetResolvable = contact.isPresent();
                combatAuthorized = targetResolvable && CombatServices.canEngage(level, author, contact.get());
            } else {
                protectedForUnknownSource = CombatServices.isProtectedForEntityDamage(
                        level, new Actor(null, "", null), target);
            }
            return allowsEntityEffect(true, sourceConfirmed, false,
                    target instanceof net.minecraft.world.entity.player.Player, targetResolvable,
                    combatAuthorized, protectedForUnknownSource);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean allowsEntityEffect(boolean guardedMilitaryPath, boolean sourceIdentityConfirmed, boolean self,
            boolean playerTarget, boolean targetResolvable, boolean combatAuthorized,
            boolean protectedForUnknownSource) {
        return !guardedMilitaryPath || !NativeExplosionProtection.shouldRestrictEntity(
                sourceIdentityConfirmed, self, playerTarget, targetResolvable, combatAuthorized,
                protectedForUnknownSource);
    }

    static Scope operationScope(ServerLevel level, Scope parent) {
        Budget budget = parent != null && parent.level == level ? parent.budget : new Budget();
        return new Scope(level, budget);
    }

    private static Actor confirmedEffectAuthor(ServerLevel level, Entity[] sourceCandidates) {
        if (level == null || sourceCandidates == null || level.getServer() == null ||
                !level.getServer().isSameThread()) return null;
        Actor selected = null;
        for (Entity candidate : sourceCandidates) {
            if (candidate == null) continue;
            if (candidate.level() != level) return null;
            Actor evidence;
            if (candidate instanceof ServerPlayer) {
                evidence = CombatServices.actor(level, candidate);
            } else if (candidate instanceof Projectile || CombatServices.projectile(candidate)) {
                evidence = NativeExplosionProtection.confirmedAuthor(level, candidate);
            } else {
                continue;
            }
            if (!CombatServices.identityConfirmed(level, evidence)) return null;
            if (selected != null && !selected.owner().equals(evidence.owner())) return null;
            selected = evidence;
        }
        return selected;
    }

    private static void runOperation(LevelAccessor world, Entity source, boolean sourceIsAuthor,
                                     Runnable action) {
        if (action == null) return;
        Deque<Scope> stack = SCOPES.get();
        Scope parent = stack.peek();
        ServerLevel level = world instanceof ServerLevel server ? server : null;
        Scope scope = operationScope(level, parent);
        if (sourceIsAuthor) {
            scope.source = source;
            scope.author = confirmedAuthor(level, source);
        }
        stack.push(scope);
        try {
            action.run();
        } finally {
            popScope(stack, scope);
        }
    }

    /** Scope only the synchronous event dispatch from an exact Level.explode call in a Warium procedure. */
    public static Explosion runNativeExplosion(Level level, Entity source, double x, double y, double z,
            float radius, Supplier<Explosion> action) {
        if (level == null || action == null) return null;
        Deque<Scope> stack = SCOPES.get();
        Scope parent = stack.peek();
        ServerLevel server = level instanceof ServerLevel value ? value : null;
        Scope scope = operationScope(server, parent);
        scope.author = source == null ? null : confirmedAuthor(server, source);
        scope.source = source;
        scope.explosionCall = new ExplosionCall(source, x, y, z, radius);
        scope.explosionDepth = 1;
        stack.push(scope);
        try {
            return action.get();
        } finally {
            popScope(stack, scope);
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
                scope = operationScope(world instanceof ServerLevel server ? server : null, null);
                stack.push(scope);
            } else scope = null;
        }
        Scope effective = scope != null ? scope : stack.peek();
        try {
            if (effective == null) return false;
            return effective.allow(world, position);
        } finally {
            if (temporary && scope != null) popScope(stack, scope);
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

    static int activeEffectContextDepth() {
        Deque<EffectContext> stack = EFFECT_CONTEXTS.get();
        int depth = stack.size();
        if (depth == 0) EFFECT_CONTEXTS.remove();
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

    private static void popScope(Deque<Scope> stack, Scope scope) {
        if (!stack.isEmpty() && stack.peek() == scope) stack.pop();
        else stack.remove(scope);
        if (stack.isEmpty()) SCOPES.remove();
    }

    private static void popEffectContext(Deque<EffectContext> stack, EffectContext context) {
        if (!stack.isEmpty() && stack.peek() == context) stack.pop();
        else stack.remove(context);
        if (stack.isEmpty()) EFFECT_CONTEXTS.remove();
    }

    private static Actor confirmedAuthor(ServerLevel level, Entity source) {
        if (level == null || source == null || source.level() != level || level.getServer() == null ||
                !level.getServer().isSameThread()) return null;
        return NativeExplosionProtection.confirmedAuthor(level, source);
    }

    static final class Scope {
        final ServerLevel level;
        final Budget budget;
        Actor author;
        private Entity source;
        private ExplosionCall explosionCall;
        private int explosionDepth;

        Scope(ServerLevel level) {
            this(level, new Budget());
        }

        Scope(ServerLevel level, Budget budget) {
            this.level = level;
            this.budget = budget;
        }

        Actor scopedAuthor() {
            return author;
        }

        boolean sharesBudgetWith(Scope other) {
            return other != null && budget == other.budget;
        }

        private boolean allow(LevelAccessor world, BlockPos position) {
            budget.mutationCount++;
            boolean thread = level != null && level.getServer() != null && level.getServer().isSameThread();
            boolean physical = thread && world == level && position != null &&
                    FtbTerritoryAdapter.validatedBlockPos(net.minecraft.world.phys.Vec3.atCenterOf(position),
                            level.getMinBuildHeight(), level.getMaxBuildHeight()) != null &&
                    level.getWorldBorder().isWithinBounds(position);
            boolean loaded = physical && level.hasChunkAt(position);
            if (!budgetAvailable(budget.mutationCount - 1, budget.territories.size(),
                    position != null && budget.territories.containsKey(new ChunkPos(position).toLong()))) return false;
            if (!physical || !loaded) return false;
            try {
                if (CombatServices.sableSubLevelAt(level, position) != null) return false;
                long key = new ChunkPos(position).toLong();
                FtbTerritoryAdapter.Territory territory = budget.territories.get(key);
                if (territory == null) {
                    if (budget.territories.size() >= MAX_TERRITORY_CHUNKS) return false;
                    territory = FtbTerritoryAdapter.resolve(level, position, null);
                    budget.territories.put(key, territory);
                }
                boolean colony = net.neoforged.fml.ModList.get().isLoaded("minecolonies") &&
                        com.minecolonies.api.colony.IColonyManager.getInstance()
                                .isCoordinateInAnyColony(level, position);
                return allowsMutation(territory, thread, physical, loaded, false, colony,
                        budgetAvailable(budget.mutationCount - 1, budget.territories.size(), true));
            } catch (RuntimeException unavailable) {
                return false;
            }
        }
    }

    static final class Budget {
        final Map<Long, FtbTerritoryAdapter.Territory> territories = new HashMap<>();
        int mutationCount;
    }

    private record EffectContext(ServerLevel level, Actor author) {}

    private record ExplosionCall(Entity source, double x, double y, double z, float radius) {
        private boolean matches(Explosion explosion) {
            return explosion != null && matchesExplosionCall(source, x, y, z, radius,
                    explosion.getDirectSourceEntity(), explosion.center(), explosion.radius());
        }
    }
}
