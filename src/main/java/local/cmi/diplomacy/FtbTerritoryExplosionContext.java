package local.cmi.diplomacy;

import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.ArrayDeque;
import java.util.Deque;
import local.cmi.core.Actor;
import local.cmi.core.CombatServices;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Synchronous, per-explosion authorization used only by FTB Chunks' chunk predicate. */
public final class FtbTerritoryExplosionContext {
    private static final ThreadLocal<Deque<Scope>> SCOPES = ThreadLocal.withInitial(ArrayDeque::new);
    private static final double MAX_HORIZONTAL = 30_000_000.0;

    private FtbTerritoryExplosionContext() {}

    /** Called by the FTB method wrapper; the original method always runs and the scope always closes. */
    public static void runFtbExplosion(Level level, Explosion explosion, Runnable original) {
        Actor actor = level instanceof ServerLevel server ? accreditedActor(server, explosion) : null;
        runScoped(level, explosion, actor, actor != null, original);
    }

    /** Current CMI event authority; cmiManagedShot is a CMI-issued launch marker, not an owner UUID alone. */
    public static boolean isAccredited(ServerLevel level, Explosion explosion, Actor expectedActor) {
        Actor actual = accreditedActor(level, explosion);
        return actual != null && expectedActor != null && actual.equals(expectedActor);
    }

    private static Actor accreditedActor(ServerLevel level, Explosion explosion) {
        if (level == null || explosion == null || !level.getServer().isSameThread()) return null;
        try {
            Entity source = explosion.getDirectSourceEntity();
            if (source == null || source.level() != level || !CombatServices.projectile(source)) return null;
            var tag = source.getPersistentData();
            if (!tag.contains("cmiManagedShot", Tag.TAG_BYTE) || !tag.getBoolean("cmiManagedShot") ||
                    !tag.hasUUID("cmiOwner")) return null;
            Actor nativeOwner = null;
            boolean nativeIdentityConfirmed = false;
            if (source instanceof Projectile projectile && projectile.getOwner() != null) {
                nativeOwner = CombatServices.actor(level, projectile.getOwner());
                nativeIdentityConfirmed = CombatServices.identityConfirmed(level, nativeOwner);
            }
            return selectAccreditedAuthor(tag, nativeOwner, nativeIdentityConfirmed);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    /** Production author-selection contract: complete historical provenance wins; otherwise require a confirmed native owner. */
    static Actor selectAccreditedAuthor(CompoundTag tag, Actor nativeOwner, boolean nativeIdentityConfirmed) {
        if (tag == null || !tag.contains("cmiManagedShot", Tag.TAG_BYTE) || !tag.getBoolean("cmiManagedShot") ||
                !tag.hasUUID("cmiOwner")) return null;
        Actor historical = CombatServices.projectileAuthor(tag);
        if (historical != null) {
            if (!historical.owner().equals(tag.getUUID("cmiOwner"))) return null;
            if (nativeOwner != null && (nativeOwner.owner() == null ||
                    !historical.owner().equals(nativeOwner.owner()))) return null;
            return historical;
        }
        return nativeIdentityConfirmed && nativeOwner != null && nativeOwner.owner() != null &&
                nativeOwner.owner().equals(tag.getUUID("cmiOwner")) ? nativeOwner : null;
    }

    static void runScoped(Level level, Explosion explosion, Actor actor, boolean accredited, Runnable action) {
        if (action == null) throw new IllegalArgumentException("original FTB explosion handler is required");
        Deque<Scope> stack = SCOPES.get();
        Scope scope = new Scope(level, explosion, actor, accredited && level instanceof ServerLevel && actor != null);
        stack.push(scope);
        try {
            action.run();
        } finally {
            if (!stack.isEmpty() && stack.peek() == scope) stack.pop();
            else stack.remove(scope);
            if (stack.isEmpty()) SCOPES.remove();
        }
    }

    static boolean permitsChunk(TerritoryDecision decision) {
        return decision != null && FtbTerritoryAdapter.allowsStructuralWarDamage(decision.territory(),
                decision.attackerOwner(), decision.accredited(), decision.dimensionMatches(),
                decision.physicalPositionValid(), decision.reciprocalWar());
    }

    static boolean hasActiveScope() {
        Deque<Scope> stack = SCOPES.get();
        boolean active = !stack.isEmpty();
        if (!active) SCOPES.remove();
        return active;
    }

    /** True only for the currently evaluated chunk of a scoped, accredited CMI explosion. */
    public static boolean allows(ChunkDimPos chunk) {
        Deque<Scope> stack = SCOPES.get();
        if (stack.isEmpty()) {
            SCOPES.remove();
            return false;
        }
        Scope scope = stack.peek();
        if (scope == null || !scope.accredited() || chunk == null ||
                !(scope.level() instanceof ServerLevel level) || !(scope.explosion() instanceof Explosion explosion) ||
                !level.getServer().isSameThread() || !level.dimension().equals(chunk.dimension())) return false;

        try {
            Vec3 center = explosion.center();
            long blockX = (long) chunk.x() * 16L + 8L;
            long blockZ = (long) chunk.z() * 16L + 8L;
            if (Math.abs(blockX) >= MAX_HORIZONTAL || Math.abs(blockZ) >= MAX_HORIZONTAL ||
                    !Double.isFinite(center.y)) return false;
            Vec3 probe = new Vec3(blockX, center.y, blockZ);
            BlockPos block = FtbTerritoryAdapter.validatedBlockPos(probe,
                    level.getMinBuildHeight(), level.getMaxBuildHeight());
            if (block == null || !level.getWorldBorder().isWithinBounds(block) || !level.hasChunkAt(block)) return false;
            ChunkPos actual = new ChunkPos(block);
            if (actual.x != chunk.x() || actual.z != chunk.z()) return false;

            FtbTerritoryAdapter.Territory territory = FtbTerritoryAdapter.resolve(level, probe, scope.actor().owner());
            boolean reciprocalWar = territory.status() == FtbTerritoryAdapter.Status.CLAIMED &&
                    FtbDiplomacyAdapter.isReciprocalWar(scope.actor().owner(), territory.team());
            return permitsChunk(new TerritoryDecision(scope.actor().owner(), scope.accredited(),
                    level.dimension().equals(chunk.dimension()), true, territory, reciprocalWar));
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    record TerritoryDecision(java.util.UUID attackerOwner, boolean accredited, boolean dimensionMatches,
                             boolean physicalPositionValid, FtbTerritoryAdapter.Territory territory,
                             boolean reciprocalWar) {}

    private record Scope(Object level, Object explosion, Actor actor, boolean accredited) {}
}
