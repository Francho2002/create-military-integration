package local.cmi.diplomacy;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import local.cmi.core.Actor;
import local.cmi.core.CombatServices;
import local.cmi.core.TargetId;
import local.cmi.core.WarnauticsNativeControlsPolicy;
import local.cmi.diplomacy.WariumWorldMutationProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.LevelAccessor;

/** Bounded, operation-local effect policy for audited Warnautics calls. */
public final class WarnauticsEffectProtection {
    public static final int MAX_ENTITY_CHECKS = 256;
    private static final ThreadLocal<Deque<EffectScope>> EFFECTS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<Explosion>> EXPLOSIONS = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<C4RemovalScope>> C4_REMOVALS = ThreadLocal.withInitial(ArrayDeque::new);

    private WarnauticsEffectProtection() {}

    /** Scopes a native mine detonation; nested effects share its finite query budget, never its author. */
    public static void runMineDetonation(LevelAccessor world, Entity source, Runnable action) {
        runNativeEffectOperation(world, source, action);
    }

    /** Scopes one audited Warnautics blast body and carries only its explicit source or active C4 provenance. */
    public static void runNativeEffectOperation(LevelAccessor world, Entity source, Runnable action) {
        if (action == null || !(world instanceof ServerLevel level) || level.getServer() == null ||
                !level.getServer().isSameThread()) return;
        Deque<EffectScope> stack = EFFECTS.get();
        EffectScope parent = stack.peek();
        EntityBudget budget = parent != null && parent.level == level ? parent.budget : new EntityBudget();
        Actor componentAuthor = source == null ? currentC4Author(level) : null;
        EffectScope scope = new EffectScope(level, source, componentAuthor, budget);
        stack.push(scope);
        try { WariumWorldMutationProtection.runOperation(level, action); }
        finally { pop(stack, scope); if (stack.isEmpty()) EFFECTS.remove(); }
    }

    /** Removes only unapproved blocks from this exact Warnautics explosion before native finalization. */
    public static void restrictExplosionBlocks(ServerLevel level, Explosion explosion) {
        if (level == null || explosion == null || level.getServer() == null ||
                !level.getServer().isSameThread() || explosion.getIndirectSourceEntity() != null &&
                explosion.getIndirectSourceEntity().level() != level) return;
        removeDeniedExplosionBlocks(explosion.getToBlow(),
                position -> WariumWorldMutationProtection.allowWorldMutation(level, position));
    }

    /** Production list filter factored for deterministic regression; overflow denies the whole mutation list. */
    public static int removeDeniedExplosionBlocks(List<BlockPos> affected, Predicate<BlockPos> allowMutation) {
        if (affected == null || allowMutation == null) return 0;
        int before = affected.size();
        if (before > WariumWorldMutationProtection.MAX_MUTATIONS) {
            affected.clear();
            return before;
        }
        affected.removeIf(position -> position == null || !allowMutation.test(position));
        return before - affected.size();
    }

    /** Direct pressure effects are accepted only inside the exact audited mine operation. */
    public static boolean allowEntityEffect(Entity target) {
        if (target == null || !(target.level() instanceof ServerLevel level) || level.getServer() == null ||
                !level.getServer().isSameThread()) return false;
        Deque<EffectScope> stack = EFFECTS.get();
        EffectScope scope = stack.peek();
        if (scope == null || scope.level != level || !scope.budget.reserve() || target.isRemoved() ||
                !target.isAlive() || target.level() != level || level.getEntity(target.getUUID()) != target) {
            if (stack.isEmpty()) EFFECTS.remove();
            return false;
        }
        BlockPos position = FtbTerritoryAdapter.validatedBlockPos(target.position(),
                level.getMinBuildHeight(), level.getMaxBuildHeight());
        if (position == null || !level.getWorldBorder().isWithinBounds(position) || !level.hasChunkAt(position)) return false;
        try {
            Actor author = scope.source == null || scope.source.level() != level
                    ? scope.componentAuthor : NativeExplosionProtection.confirmedAuthor(level, scope.source);
            if (author != null && CombatServices.identityConfirmed(level, author)) {
                var contact = CombatServices.resolve(level,
                        new TargetId(TargetId.Kind.ENTITY, target.getUUID())).orElse(null);
                boolean allowed = contact != null && CombatServices.canEngage(level, author, contact);
                return WarnauticsNativeControlsPolicy.knownEntityEffectAllowed(true, true, true, true, allowed);
            }
            boolean protectedTarget = target instanceof net.minecraft.world.entity.player.Player ||
                    NativeExplosionProtection.protectedPosition(level, position, scope.territoryByChunk);
            return WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(true, true, true,
                    target instanceof net.minecraft.world.entity.player.Player, protectedTarget);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Marks only the exact Explosion instance currently executing, including a legitimate null-source C4 call. */
    public static void runExplosionInstance(Explosion explosion, Runnable action) {
        if (explosion == null || action == null) return;
        Deque<Explosion> stack = EXPLOSIONS.get();
        stack.push(explosion);
        try { action.run(); }
        finally { pop(stack, explosion); if (stack.isEmpty()) EXPLOSIONS.remove(); }
    }

    public static boolean isCurrentExplosion(ServerLevel level, Explosion explosion) {
        if (level == null || explosion == null || level.getServer() == null || !level.getServer().isSameThread()) return false;
        Deque<Explosion> stack = EXPLOSIONS.get();
        Explosion current = stack.peek();
        if (current == null && stack.isEmpty()) EXPLOSIONS.remove();
        Entity source = current == null ? null : current.getDirectSourceEntity();
        return current == explosion && (source == null || source.level() == level);
    }

    public static void runC4Removal(ServerLevel level, BlockPos position, Runnable action) {
        if (action == null || level == null || position == null || level.getServer() == null ||
                !level.getServer().isSameThread()) return;
        Deque<C4RemovalScope> stack = C4_REMOVALS.get();
        C4RemovalScope scope = new C4RemovalScope(level, position.immutable(), currentC4Owner(level, position));
        stack.push(scope);
        try { action.run(); }
        finally { pop(stack, scope); if (stack.isEmpty()) C4_REMOVALS.remove(); }
    }

    /** Records the actual result of C4's native source-block removal. */
    public static void recordC4Removal(ServerLevel level, BlockPos position, boolean removed) {
        C4RemovalScope scope = C4_REMOVALS.get().peek();
        if (scope != null && scope.level == level && scope.position.equals(position)) scope.removed = removed;
    }

    public static boolean c4FollowUpAllowed(ServerLevel level, BlockPos position) {
        Deque<C4RemovalScope> stack = C4_REMOVALS.get();
        C4RemovalScope scope = stack.peek();
        if (scope == null && stack.isEmpty()) C4_REMOVALS.remove();
        return WarnauticsNativeControlsPolicy.c4FollowUpAllowed(scope != null,
                scope != null && scope.level == level, scope != null && scope.position.equals(position),
                scope != null && scope.removed);
    }

    public static boolean c4FollowUpAllowed(ServerLevel level) {
        Deque<C4RemovalScope> stack = C4_REMOVALS.get();
        C4RemovalScope scope = stack.peek();
        if (scope == null && stack.isEmpty()) C4_REMOVALS.remove();
        return WarnauticsNativeControlsPolicy.c4FollowUpAllowed(scope != null,
                scope != null && scope.level == level, scope != null, scope != null && scope.removed);
    }

    static boolean entityBudgetAvailable(int used) { return used >= 0 && used < MAX_ENTITY_CHECKS; }

    public static boolean skipBlastTarget(boolean nativeIgnored, boolean cmiAllowed) {
        return WarnauticsNativeControlsPolicy.skipBlastTarget(nativeIgnored, cmiAllowed);
    }

    private static Actor currentC4Author(ServerLevel level) {
        Deque<C4RemovalScope> stack = C4_REMOVALS.get();
        C4RemovalScope scope = stack.peek();
        if (scope == null && stack.isEmpty()) C4_REMOVALS.remove();
        return scope != null && scope.level == level && scope.removed ? scope.author : null;
    }

    private static Actor currentC4Owner(ServerLevel level, BlockPos position) {
        if (!level.hasChunkAt(position)) return null;
        try {
            if (CombatServices.sableSubLevelAt(level, position) != null) return null;
            BlockEntity component = level.getBlockEntity(position);
            if (component == null || component.isRemoved() || component.getLevel() != level ||
                    !component.getBlockPos().equals(position)) return null;
            var key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(component.getType());
            if (key == null || !"cbc_more_content:c4".equals(key.toString())) return null;
            Actor author = CombatServices.actor(level, position);
            return CombatServices.identityConfirmed(level, author) ? author : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static <T> void pop(Deque<T> stack, T scope) {
        if (!stack.isEmpty() && stack.peek() == scope) stack.pop();
        else stack.remove(scope);
    }

    private static final class EffectScope {
        private final ServerLevel level;
        private final Entity source;
        private final Actor componentAuthor;
        private final EntityBudget budget;
        private final Map<Long, FtbTerritoryAdapter.Territory> territoryByChunk = new HashMap<>();
        private EffectScope(ServerLevel level, Entity source, Actor componentAuthor, EntityBudget budget) {
            this.level = level; this.source = source; this.componentAuthor = componentAuthor; this.budget = budget;
        }
    }

    private static final class EntityBudget {
        private int used;
        private boolean reserve() {
            if (!entityBudgetAvailable(used)) return false;
            used++;
            return true;
        }
    }

    private static final class C4RemovalScope {
        private final ServerLevel level;
        private final BlockPos position;
        private final Actor author;
        private boolean removed;
        private C4RemovalScope(ServerLevel level, BlockPos position, Actor author) {
            this.level = level; this.position = position; this.author = author;
        }
    }
}
