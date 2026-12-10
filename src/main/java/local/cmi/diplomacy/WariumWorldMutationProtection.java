package local.cmi.diplomacy;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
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
    static final int MAX_MILITARY_ENTITY_EFFECT_CHECKS = 256;
    private static final ThreadLocal<Deque<Scope>> SCOPES = ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<EffectContext>> EFFECT_CONTEXTS =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<AirWarExplosionContext>> AIR_WAR_EXPLOSION_CONTEXTS =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<AirWarDamageContext>> AIR_WAR_DAMAGE_CONTEXTS =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<OriginContext>> ORIGIN_CONTEXTS =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static final ThreadLocal<Deque<FallingBlockConversionContext>> FALLING_BLOCK_CONTEXTS =
            ThreadLocal.withInitial(ArrayDeque::new);
    private static final String TOXIC_CLOUD_PROVENANCE_KEY = "cmiWariumToxicCloudProvenance";
    private static final String TOXIC_CLOUD_MILITARY_V1 = "military.v1";
    private static final String TOXIC_CLOUD_ENTITY = "com.wariumce.entity.ToxicCloudDetectorEntity";

    private WariumWorldMutationProtection() {}

    /** Wrap a verified Warium procedure. Nested procedures on the same level share only this operation's budget. */
    public static void runOperation(LevelAccessor world, Runnable action) {
        runOperation(world, null, false, action);
    }

    /** Result-preserving operation scope for exact native mutation methods with a return value. */
    public static <T> T runOperationResult(LevelAccessor world, Supplier<T> action) {
        if (action == null) return null;
        Deque<Scope> stack = SCOPES.get();
        Scope scope = operationScope(world instanceof ServerLevel server ? server : null, stack.peek());
        stack.push(scope);
        try {
            return action.get();
        } finally {
            popScope(stack, scope);
        }
    }

    /** Result-preserving, one-operation gate for native procedures that discard setBlock's result. */
    public static <T> T runWorldMutationResultIfAllowed(LevelAccessor world, BlockPos position,
            Supplier<T> action, T deniedResult) {
        if (action == null) return deniedResult;
        return runOperationResult(world, () -> runAuthorizedMutationResult(
                allowWorldMutation(world, position), action, deniedResult));
    }

    /**
     * Scopes the exact PE helper that first removes a source block and then asks vanilla to create debris.
     * Authorization is performed once at the actual source setBlock callsite; a failed native write is
     * recorded so the later FallingBlockEntity.fall invocation cannot continue.
     */
    public static <T> T runFallingBlockConversion(ServerLevel level, BlockPos sourcePosition,
            Supplier<T> action) {
        if (level == null || sourcePosition == null || action == null || level.getServer() == null ||
                !level.getServer().isSameThread()) return null;
        return runOperationResult(level,
                () -> runFallingBlockConversionContext(level, sourcePosition, action));
    }

    /** Production scope body factored for deterministic tests; it carries no authorization by itself. */
    static <T> T runFallingBlockConversionContext(Object worldIdentity, BlockPos sourcePosition,
            Supplier<T> action) {
        if (worldIdentity == null || sourcePosition == null || action == null) return null;
        Deque<FallingBlockConversionContext> stack = FALLING_BLOCK_CONTEXTS.get();
        FallingBlockConversionContext context = new FallingBlockConversionContext(worldIdentity, sourcePosition);
        stack.push(context);
        try {
            return action.get();
        } finally {
            popFallingBlockContext(stack, context);
        }
    }

    /**
     * Runs the exact source-removal callsite for PE debris. It requires the matching conversion scope,
     * authorizes once at the mutation point, and records the native setBlock result (including other mods'
     * cancellation). A missing/mismatched scope fails before the original mutation is invoked.
     */
    public static boolean attemptFallingBlockSourceRemoval(Object world, BlockPos position,
            BooleanSupplier authorize, BooleanSupplier removeSource) {
        Deque<FallingBlockConversionContext> stack = FALLING_BLOCK_CONTEXTS.get();
        FallingBlockConversionContext context = stack.peek();
        if (context == null && stack.isEmpty()) FALLING_BLOCK_CONTEXTS.remove();
        if (context == null || authorize == null || removeSource == null ||
                !context.beginSourceRemoval(world, position)) return false;
        if (!authorize.getAsBoolean()) return false;
        boolean removed = removeSource.getAsBoolean();
        context.completeSourceRemoval(removed);
        return removed;
    }

    /** Invokes vanilla debris creation only after this exact scoped source block was actually removed. */
    public static <T> T runFallingBlockFall(Object world, BlockPos position, Supplier<T> fall, T deniedResult) {
        Deque<FallingBlockConversionContext> stack = FALLING_BLOCK_CONTEXTS.get();
        FallingBlockConversionContext context = stack.peek();
        if (context == null && stack.isEmpty()) FALLING_BLOCK_CONTEXTS.remove();
        return context != null && context.consumeFall(world, position) && fall != null ? fall.get() : deniedResult;
    }

    static <T> T runAuthorizedMutationResult(boolean allowed, Supplier<T> action, T deniedResult) {
        return allowed && action != null ? action.get() : deniedResult;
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
        runEntityEffectOperation(world, sourceCandidates, -1, false, false, action);
    }

    /** Bounds one exact native weapon-effect operation while retaining verified source identity when present. */
    public static void runBoundedEntityEffectOperation(LevelAccessor world, Entity[] sourceCandidates,
            Runnable action) {
        runEntityEffectOperation(world, sourceCandidates, MAX_MILITARY_ENTITY_EFFECT_CHECKS, false, false, action);
    }

    /** Bounds one Air War effect operation; explosion identity is scoped separately at its exact callsite. */
    public static void runAirWarEffectOperation(LevelAccessor world, Entity source, Runnable action) {
        runAirWarEntityEffectOperation(world, source == null ? null : new Entity[] {source}, action);
    }

    /** Bounds a complete Air War entity-effect flow, sharing its budget with nested Air War checks. */
    public static void runAirWarEntityEffectOperation(LevelAccessor world, Entity[] sourceCandidates,
            Runnable action) {
        runEntityEffectOperation(world, sourceCandidates, MAX_MILITARY_ENTITY_EFFECT_CHECKS,
                false, true, action);
    }

    /** Applies the current CMI entity-protection policy to one exact Air War damage target. */
    public static boolean allowAirWarEntityEffect(LevelAccessor world, Entity source, Entity target) {
        if (target == null) return false;
        if (world == null || target.level() != world) return false;
        if (target.level().isClientSide()) return true;
        if (!(world instanceof ServerLevel level) || level.getServer() == null ||
                !level.getServer().isSameThread()) return false;

        if (isCurrentAirWarEntityEffectContext(level, source)) return allowEntityEffect(target);

        boolean[] allowed = {false};
        runAirWarEffectOperation(level, source, () -> allowed[0] = allowEntityEffect(target));
        return allowed[0];
    }

    /** Scopes the exact delayed Air War callback so dependent native effects can follow hurt's actual result. */
    public static void runAirWarDamageCallback(Runnable action) {
        if (action == null) return;
        Deque<AirWarDamageContext> stack = AIR_WAR_DAMAGE_CONTEXTS.get();
        AirWarDamageContext context = new AirWarDamageContext();
        stack.push(context);
        try {
            action.run();
        } finally {
            popAirWarDamageContext(stack, context);
        }
    }

    /** Records the result at Air War's exact LivingEntity.hurt callsite. */
    public static void recordAirWarDamageResult(boolean applied) {
        AirWarDamageContext context = AIR_WAR_DAMAGE_CONTEXTS.get().peek();
        if (context != null) context.applied = applied;
    }

    /** True only after this exact callback's native hurt call returned true. */
    public static boolean airWarDamageApplied() {
        AirWarDamageContext context = AIR_WAR_DAMAGE_CONTEXTS.get().peek();
        return context != null && context.applied;
    }

    /** Runs an exact Air War callback side effect only after its native hurt call succeeds. */
    public static void runAirWarSecondaryEffectIfDamageApplied(Runnable action) {
        if (action != null && airWarDamageApplied()) action.run();
    }

    /** Bounded context for exact Project: Explosive effect routes; unlike shared Warium calls it fails closed unscoped. */
    public static void runBoundedProjectExplosiveEffectOperation(LevelAccessor world, Entity[] sourceCandidates,
            Runnable action) {
        runEntityEffectOperation(world, sourceCandidates, MAX_MILITARY_ENTITY_EFFECT_CHECKS, true, false, action);
    }

    /** Bounded context for the exact PE smoke helper, whose static API carries no source entity. */
    public static void runBoundedUnattributedProjectExplosiveEffectOperation(LevelAccessor world, Runnable action) {
        runEntityEffectOperation(world, null, MAX_MILITARY_ENTITY_EFFECT_CHECKS, true, false, action);
    }

    /** Bounds per-target policy reads for C4's recurring toxic-cloud and bomb-radiation effects. */
    public static void runBoundedUnattributedEntityEffectOperation(LevelAccessor world, Runnable action) {
        runEntityEffectOperation(world, null, MAX_MILITARY_ENTITY_EFFECT_CHECKS, false, false, action);
    }

    private static void runEntityEffectOperation(LevelAccessor world, Entity[] sourceCandidates,
            int maxEffectChecks, boolean projectExplosive, Runnable action) {
        runEntityEffectOperation(world, sourceCandidates, maxEffectChecks, projectExplosive, false, action);
    }

    private static void runEntityEffectOperation(LevelAccessor world, Entity[] sourceCandidates,
            int maxEffectChecks, boolean projectExplosive, boolean airWarEffect, Runnable action) {
        if (action == null) return;
        Deque<Scope> stack = SCOPES.get();
        ServerLevel level = world instanceof ServerLevel server ? server : null;
        Scope scope = operationScope(level, stack.peek());
        Actor author = confirmedEffectAuthor(level, sourceCandidates);
        Deque<EffectContext> effectContexts = EFFECT_CONTEXTS.get();
        EffectContext parent = effectContexts.peek();
        EntityEffectBudget budget = airWarEffect && parent != null && parent.airWarEffect &&
                parent.level == level ? parent.budget : new EntityEffectBudget(maxEffectChecks);
        EffectContext effectContext = new EffectContext(level, author, budget, projectExplosive,
                airWarEffect, sourceCandidates);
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
        runEntityEffectOperation(world, null, -1, false, false, action);
    }

    /** Scope only the two bytecode-verified gas-bomb callers that create military toxic clouds. */
    public static void runMilitaryToxicCloudSpawnOperation(LevelAccessor world, Runnable action) {
        runOriginOperation(world, Origin.MILITARY_TOXIC_CLOUD, action);
    }

    /** Scope only the fission/fusion bomb callers of the otherwise shared Rad1TickProcedure. */
    public static void runMilitaryRadiationOperation(LevelAccessor world, Runnable action) {
        runOriginOperation(world, Origin.MILITARY_RADIATION, action);
    }

    private static void runOriginOperation(LevelAccessor world, Origin origin, Runnable action) {
        if (action == null) return;
        ServerLevel level = world instanceof ServerLevel server ? server : null;
        if (level == null || level.getServer() == null || !level.getServer().isSameThread()) {
            action.run();
            return;
        }
        OriginContext context = new OriginContext(level, origin);
        runOriginContext(context, action);
    }

    static void runOriginContext(OriginContext context, Runnable action) {
        if (context == null || action == null) return;
        Deque<OriginContext> stack = ORIGIN_CONTEXTS.get();
        stack.push(context);
        try {
            action.run();
        } finally {
            popOriginContext(stack, context);
        }
    }

    /** Called only around GasExplosionProcedure.addFreshEntity in the exact Warium procedure. */
    public static void markToxicCloudMilitaryOriginIfCurrent(ServerLevel level, Entity entity) {
        if (level == null || entity == null || entity.level() != level || level.getServer() == null ||
                !level.getServer().isSameThread()) return;
        Deque<OriginContext> stack = ORIGIN_CONTEXTS.get();
        OriginContext context = stack.peek();
        boolean matchingOrigin = context != null && context.level == level &&
                context.origin == Origin.MILITARY_TOXIC_CLOUD;
        boolean exactCloudClass = TOXIC_CLOUD_ENTITY.equals(entity.getClass().getName());
        if (!shouldMarkToxicCloud(level.getServer().isSameThread(), matchingOrigin, exactCloudClass)) {
            if (stack.isEmpty()) ORIGIN_CONTEXTS.remove();
            return;
        }
        entity.getPersistentData().putString(TOXIC_CLOUD_PROVENANCE_KEY, TOXIC_CLOUD_MILITARY_V1);
    }

    /** A present unknown/malformed marker is guarded conservatively, but never supplies an author. */
    public static boolean shouldGuardToxicCloudEffects(Entity entity) {
        return entity != null && shouldGuardToxicCloudEffects(entity.getClass().getName(), entity.getPersistentData());
    }

    static boolean shouldMarkToxicCloud(boolean serverThread, boolean matchingOrigin, boolean exactCloudClass) {
        return serverThread && matchingOrigin && exactCloudClass;
    }

    static ToxicCloudProvenance toxicCloudProvenance(CompoundTag data) {
        if (data == null || !data.contains(TOXIC_CLOUD_PROVENANCE_KEY)) return ToxicCloudProvenance.UNMARKED;
        if (data.contains(TOXIC_CLOUD_PROVENANCE_KEY, Tag.TAG_STRING) &&
                TOXIC_CLOUD_MILITARY_V1.equals(data.getString(TOXIC_CLOUD_PROVENANCE_KEY)))
            return ToxicCloudProvenance.MILITARY_V1;
        return ToxicCloudProvenance.UNKNOWN_MARKER;
    }

    static boolean shouldGuardToxicCloudEffects(String entityClassName, CompoundTag data) {
        return TOXIC_CLOUD_ENTITY.equals(entityClassName) &&
                toxicCloudProvenance(data) != ToxicCloudProvenance.UNMARKED;
    }

    /** The inner procedure guard is active only for an exact synchronous fission/fusion caller. */
    public static boolean isCurrentMilitaryRadiationOperation(LevelAccessor world) {
        if (!(world instanceof ServerLevel level) || level.getServer() == null || !level.getServer().isSameThread())
            return false;
        Deque<OriginContext> stack = ORIGIN_CONTEXTS.get();
        OriginContext context = stack.peek();
        if (context == null || context.level != level || context.origin != Origin.MILITARY_RADIATION) {
            if (stack.isEmpty()) ORIGIN_CONTEXTS.remove();
            return false;
        }
        return true;
    }

    /** Testable side-effect gate used by the landmine wrapper after its live territorial decision. */
    static boolean runAuthorizedMutation(boolean allowed, Runnable action) {
        if (!allowed || action == null) return false;
        action.run();
        return true;
    }

    public static boolean runWorldMutationIfAllowed(LevelAccessor world, BlockPos position, Runnable action) {
        return runAuthorizedMutation(allowWorldMutation(world, position), action);
    }

    /** The shared Ember procedure is also used by flares and jet exhaust, which stay native. */
    public static boolean isMilitaryEmberSource(String registryId) {
        return "wariumce:ember_particle_projectile".equals(registryId) ||
                "wariumce:flame_thrower_ember".equals(registryId);
    }

    /** Revalidates a single target immediately before its direct effect is applied. */
    public static boolean allowEntityEffect(Entity target) {
        return allowEntityEffect(target, false);
    }

    /** PE-only gate: unscoped calls from its audited procedures never inherit Warium's permissive fallback. */
    public static boolean allowProjectExplosiveEntityEffect(Entity target) {
        return allowEntityEffect(target, true);
    }

    /** Evaluates an exact PE projectile entity impact with fresh, bounded identity and territory evidence. */
    public static boolean allowProjectExplosiveEntityEffectFrom(Entity source, Entity target) {
        if (source == null || target == null || source.level() != target.level() ||
                !(source.level() instanceof ServerLevel level) || level.getServer() == null ||
                !level.getServer().isSameThread()) return false;
        boolean[] allowed = {false};
        runBoundedProjectExplosiveEffectOperation(level, new Entity[] {source},
                () -> allowed[0] = allowProjectExplosiveEntityEffect(target));
        return allowed[0];
    }

    private static boolean allowEntityEffect(Entity target, boolean projectExplosiveOnly) {
        if (target == null) return false;
        if (target.level().isClientSide()) return true;

        Deque<EffectContext> effectContexts = EFFECT_CONTEXTS.get();
        EffectContext effectContext = effectContexts.peek();
        if (effectContext == null) {
            if (effectContexts.isEmpty()) EFFECT_CONTEXTS.remove();
            return effectContextAllowed(projectExplosiveOnly, false, false);
        }
        if (!effectContextAllowed(projectExplosiveOnly, true, effectContext.projectExplosive)) return false;
        if (!(target.level() instanceof ServerLevel level) || effectContext.level != level ||
                level.getServer() == null || !level.getServer().isSameThread() || target.isRemoved() ||
                !target.isAlive() || target.level() != level || level.getEntity(target.getUUID()) != target) return false;
        if (!effectContext.budget.reserve()) return false;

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

    /** Scopes only the exact Air War Level.explode call verified in safeExplode. */
    public static Explosion runAirWarExplosionCall(Level level, Entity source, double x, double y, double z,
            float radius, Supplier<Explosion> action) {
        if (level == null || action == null) return null;
        return runAirWarExplosionCallContext(level, source, x, y, z, radius, action);
    }

    /** Production scope body shared by the exact callsite and deterministic regression flow. */
    static <T> T runAirWarExplosionCallContext(Object levelIdentity, Entity source, double x, double y, double z,
            float radius, Supplier<T> action) {
        if (levelIdentity == null || action == null) return null;
        Deque<AirWarExplosionContext> stack = AIR_WAR_EXPLOSION_CONTEXTS.get();
        AirWarExplosionContext context = AirWarExplosionContext.forCall(levelIdentity, source, x, y, z, radius);
        stack.push(context);
        try {
            return action.get();
        } finally {
            popAirWarExplosionContext(stack, context);
        }
    }

    static void runAirWarExplosionCallContext(Object levelIdentity, Entity source, double x, double y, double z,
            float radius, Runnable action) {
        if (action == null) return;
        runAirWarExplosionCallContext(levelIdentity, source, x, y, z, radius, () -> {
            action.run();
            return null;
        });
    }

    /** Scopes only the exact Explosion instance used by Air War's projectile-impact utility. */
    public static void runAirWarExplosionInstance(Explosion explosion, Runnable action) {
        if (explosion == null || action == null) return;
        runAirWarExplosionInstanceContext(explosion, action);
    }

    /** Production scope body shared by the exact callsite and deterministic regression flow. */
    static void runAirWarExplosionInstanceContext(Object explosionIdentity, Runnable action) {
        if (explosionIdentity == null || action == null) return;
        Deque<AirWarExplosionContext> stack = AIR_WAR_EXPLOSION_CONTEXTS.get();
        AirWarExplosionContext context = AirWarExplosionContext.forInstance(explosionIdentity);
        stack.push(context);
        try {
            action.run();
        } finally {
            popAirWarExplosionContext(stack, context);
        }
    }

    /** True only while a null-source explosion is synchronously inside a verified Warium Level.explode call. */
    public static boolean isCurrentWariumExplosion(ServerLevel level, Explosion explosion) {
        Scope scope = current(level);
        return scope != null && scope.explosionDepth > 0 && level.getServer() != null &&
                level.getServer().isSameThread() && scope.explosionCall != null &&
                scope.explosionCall.matches(explosion);
    }

    /** True only for the exact Air War explosion call or object currently dispatching its event. */
    public static boolean isCurrentAirWarExplosion(ServerLevel level, Explosion explosion) {
        if (level == null || explosion == null || level.getServer() == null ||
                !level.getServer().isSameThread()) return false;
        Deque<AirWarExplosionContext> stack = AIR_WAR_EXPLOSION_CONTEXTS.get();
        AirWarExplosionContext context = stack.peek();
        if (context == null && stack.isEmpty()) AIR_WAR_EXPLOSION_CONTEXTS.remove();
        return context != null && context.matches(level, explosion);
    }

    /** Exact-call predicate used by the event path and production-flow regression. */
    static boolean isCurrentAirWarExplosionCall(Object levelIdentity, Entity eventSource,
            net.minecraft.world.phys.Vec3 center, float radius) {
        Deque<AirWarExplosionContext> stack = AIR_WAR_EXPLOSION_CONTEXTS.get();
        AirWarExplosionContext context = stack.peek();
        if (context == null && stack.isEmpty()) AIR_WAR_EXPLOSION_CONTEXTS.remove();
        return context != null && context.matchesCall(levelIdentity, eventSource, center, radius);
    }

    /** Exact-object predicate used by the Explosion.explode wrapper and production-flow regression. */
    static boolean isCurrentAirWarExplosionInstance(Object explosionIdentity) {
        Deque<AirWarExplosionContext> stack = AIR_WAR_EXPLOSION_CONTEXTS.get();
        AirWarExplosionContext context = stack.peek();
        if (context == null && stack.isEmpty()) AIR_WAR_EXPLOSION_CONTEXTS.remove();
        return context != null && context.explosionIdentity == explosionIdentity;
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

    static boolean entityEffectCheckAvailable(int checks, int maximum) {
        return checks >= 0 && maximum >= 0 && checks < maximum;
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

    static int activeAirWarEffectContextDepth() {
        Deque<EffectContext> stack = EFFECT_CONTEXTS.get();
        int depth = 0;
        for (EffectContext context : stack) if (context.airWarEffect) depth++;
        if (stack.isEmpty()) EFFECT_CONTEXTS.remove();
        return depth;
    }

    static int activeAirWarExplosionContextDepth() {
        Deque<AirWarExplosionContext> stack = AIR_WAR_EXPLOSION_CONTEXTS.get();
        int depth = stack.size();
        if (depth == 0) AIR_WAR_EXPLOSION_CONTEXTS.remove();
        return depth;
    }

    static int activeAirWarDamageContextDepth() {
        Deque<AirWarDamageContext> stack = AIR_WAR_DAMAGE_CONTEXTS.get();
        int depth = stack.size();
        if (depth == 0) AIR_WAR_DAMAGE_CONTEXTS.remove();
        return depth;
    }

    public static boolean isCurrentAirWarEntityEffectContext(Object worldIdentity, Entity source) {
        Deque<EffectContext> stack = EFFECT_CONTEXTS.get();
        EffectContext context = stack.peek();
        if (context == null && stack.isEmpty()) EFFECT_CONTEXTS.remove();
        return context != null && context.airWarEffect && context.level == worldIdentity &&
                sourceMatches(context.sourceCandidates, source);
    }

    static int activeAirWarEntityEffectChecks() {
        EffectContext context = EFFECT_CONTEXTS.get().peek();
        return context != null && context.airWarEffect ? context.budget.checks() : -1;
    }

    static int activeAirWarEntityEffectMaximum() {
        EffectContext context = EFFECT_CONTEXTS.get().peek();
        return context != null && context.airWarEffect ? context.budget.maximum() : -1;
    }

    static boolean reserveActiveAirWarEntityEffectCheck() {
        EffectContext context = EFFECT_CONTEXTS.get().peek();
        return context != null && context.airWarEffect && context.budget.reserve();
    }

    static int activeFallingBlockContextDepth() {
        Deque<FallingBlockConversionContext> stack = FALLING_BLOCK_CONTEXTS.get();
        int depth = stack.size();
        if (depth == 0) FALLING_BLOCK_CONTEXTS.remove();
        return depth;
    }

    static boolean activeEffectContextIsProjectExplosive() {
        Deque<EffectContext> stack = EFFECT_CONTEXTS.get();
        EffectContext context = stack.peek();
        if (context == null && stack.isEmpty()) EFFECT_CONTEXTS.remove();
        return context != null && context.projectExplosive;
    }

    static boolean effectContextAllowed(boolean projectExplosiveOnly, boolean hasContext,
            boolean contextIsProjectExplosive) {
        return !projectExplosiveOnly || hasContext && contextIsProjectExplosive;
    }

    public static boolean hasEligibleFallingPosition(boolean serverLevel, boolean sourceStateValid,
            boolean candidateInBounds, boolean candidateChunkLoaded, boolean candidateAir) {
        return serverLevel && sourceStateValid && candidateInBounds && candidateChunkLoaded && candidateAir;
    }

    static Actor activeEffectAuthor() {
        Deque<EffectContext> stack = EFFECT_CONTEXTS.get();
        EffectContext context = stack.peek();
        if (context == null && stack.isEmpty()) EFFECT_CONTEXTS.remove();
        return context == null ? null : context.author;
    }

    static int activeOriginContextDepth() {
        Deque<OriginContext> stack = ORIGIN_CONTEXTS.get();
        int depth = stack.size();
        if (depth == 0) ORIGIN_CONTEXTS.remove();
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

    private static void popAirWarExplosionContext(Deque<AirWarExplosionContext> stack,
            AirWarExplosionContext context) {
        if (!stack.isEmpty() && stack.peek() == context) stack.pop();
        else stack.remove(context);
        if (stack.isEmpty()) AIR_WAR_EXPLOSION_CONTEXTS.remove();
    }

    private static void popAirWarDamageContext(Deque<AirWarDamageContext> stack, AirWarDamageContext context) {
        if (!stack.isEmpty() && stack.peek() == context) stack.pop();
        else stack.remove(context);
        if (stack.isEmpty()) AIR_WAR_DAMAGE_CONTEXTS.remove();
    }

    private static void popOriginContext(Deque<OriginContext> stack, OriginContext context) {
        if (!stack.isEmpty() && stack.peek() == context) stack.pop();
        else stack.remove(context);
        if (stack.isEmpty()) ORIGIN_CONTEXTS.remove();
    }

    private static void popFallingBlockContext(Deque<FallingBlockConversionContext> stack,
            FallingBlockConversionContext context) {
        if (!stack.isEmpty() && stack.peek() == context) stack.pop();
        else stack.remove(context);
        if (stack.isEmpty()) FALLING_BLOCK_CONTEXTS.remove();
    }

    private static Actor confirmedAuthor(ServerLevel level, Entity source) {
        if (level == null || source == null || source.level() != level || level.getServer() == null ||
                !level.getServer().isSameThread()) return null;
        return NativeExplosionProtection.confirmedAuthor(level, source);
    }

    private static boolean sourceMatches(Entity[] candidates, Entity source) {
        if (source == null) return candidates == null || candidates.length == 0;
        if (candidates == null) return false;
        for (Entity candidate : candidates) if (candidate == source) return true;
        return false;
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

    private static final class EffectContext {
        final ServerLevel level;
        final Actor author;
        final EntityEffectBudget budget;
        final boolean projectExplosive;
        final boolean airWarEffect;
        final Entity[] sourceCandidates;

        EffectContext(ServerLevel level, Actor author, EntityEffectBudget budget, boolean projectExplosive,
                boolean airWarEffect, Entity[] sourceCandidates) {
            this.level = level;
            this.author = author;
            this.budget = budget;
            this.projectExplosive = projectExplosive;
            this.airWarEffect = airWarEffect;
            this.sourceCandidates = sourceCandidates == null ? null : sourceCandidates.clone();
        }
    }

    private static final class AirWarExplosionContext {
        private final Object levelIdentity;
        private final Object explosionIdentity;
        private final ExplosionCall call;

        private AirWarExplosionContext(Object levelIdentity, Object explosionIdentity, ExplosionCall call) {
            this.levelIdentity = levelIdentity;
            this.explosionIdentity = explosionIdentity;
            this.call = call;
        }

        static AirWarExplosionContext forCall(Object levelIdentity, Entity source,
                double x, double y, double z, float radius) {
            return new AirWarExplosionContext(levelIdentity, null,
                    new ExplosionCall(source, x, y, z, radius));
        }

        static AirWarExplosionContext forInstance(Object explosionIdentity) {
            return new AirWarExplosionContext(null, explosionIdentity, null);
        }

        boolean matches(ServerLevel level, Explosion explosion) {
            return explosionIdentity == explosion ||
                    levelIdentity == level && call != null && call.matches(explosion);
        }

        boolean matchesCall(Object level, Entity source, net.minecraft.world.phys.Vec3 center, float radius) {
            return levelIdentity == level && call != null && call.matchesCall(level, source, center, radius);
        }
    }

    private static final class AirWarDamageContext {
        private boolean applied;
    }

    static final class FallingBlockConversionContext {
        private final Object worldIdentity;
        private final BlockPos sourcePosition;
        private boolean sourceRemovalAttempted;
        private boolean sourceRemovalSucceeded;
        private boolean fallConsumed;

        FallingBlockConversionContext(Object worldIdentity, BlockPos sourcePosition) {
            this.worldIdentity = worldIdentity;
            this.sourcePosition = sourcePosition.immutable();
        }

        boolean beginSourceRemoval(Object world, BlockPos position) {
            if (world != worldIdentity || position == null || !sourcePosition.equals(position) ||
                    sourceRemovalAttempted) return false;
            sourceRemovalAttempted = true;
            return true;
        }

        void completeSourceRemoval(boolean succeeded) {
            if (sourceRemovalAttempted) sourceRemovalSucceeded = succeeded;
        }

        boolean consumeFall(Object world, BlockPos position) {
            if (world != worldIdentity || position == null || !sourcePosition.equals(position) || fallConsumed)
                return false;
            fallConsumed = true;
            return sourceRemovalAttempted && sourceRemovalSucceeded;
        }
    }

    static final class EntityEffectBudget {
        private final int maximum;
        private int checks;

        EntityEffectBudget(int maximum) {
            this.maximum = maximum;
        }

        boolean reserve() {
            if (maximum < 0) return true;
            if (!entityEffectCheckAvailable(checks, maximum)) return false;
            checks++;
            return true;
        }

        int checks() { return checks; }

        int maximum() { return maximum; }
    }

    enum ToxicCloudProvenance { UNMARKED, MILITARY_V1, UNKNOWN_MARKER }

    enum Origin { MILITARY_TOXIC_CLOUD, MILITARY_RADIATION }

    record OriginContext(ServerLevel level, Origin origin) {}

    private record ExplosionCall(Entity source, double x, double y, double z, float radius) {
        private boolean matches(Explosion explosion) {
            return explosion != null && matchesExplosionCall(source, x, y, z, radius,
                    explosion.getDirectSourceEntity(), explosion.center(), explosion.radius());
        }

        private boolean matchesCall(Object level, Entity eventSource, net.minecraft.world.phys.Vec3 center,
                float eventRadius) {
            return level != null && matchesExplosionCall(source, x, y, z, radius,
                    eventSource, center, eventRadius);
        }
    }
}
