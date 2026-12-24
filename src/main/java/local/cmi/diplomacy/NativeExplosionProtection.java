package local.cmi.diplomacy;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import local.cmi.core.Actor;
import local.cmi.core.CombatServices;
import local.cmi.core.TargetId;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Restricts the effects of native explosions whose exact source is established by the fixed JARs. */
public final class NativeExplosionProtection {
    private static final Set<String> SOURCE_IDS = Set.of(
            "more_missiles:hunter_spear_missile",
            "create_the_air_wars:fpv_drone",
            "projectexplosive:small_bomb",
            "projectexplosive:big_bomb",
            "projectexplosive:icbm",
            "projectexplosive:icbm_booster",
            "cbc_more_content:aim9",
            "cbc_more_content:c4",
            "cbc_more_content:cruise_missile",
            "cbc_more_content:unguided_rocket",
            "cbc_more_content:hydra_70",
            "cbc_more_content:grenade",
            "cbc_more_content:small_bomb",
            "cbc_more_content:sea_bomb",
            "cbc_more_content:large_sea_bomb",
            "cbc_more_content:medium_bomb",
            "cbc_more_content:large_bomb",
            "cbc_more_content:moab");
    private static final int MAX_BLOCKS = 12_000;
    private static final int MAX_TERRITORY_CHUNKS = 256;
    private static final int MAX_ENTITIES = 256;

    private NativeExplosionProtection() {}

    static boolean recognizesSourceId(String registryId) {
        return registryId != null && SOURCE_IDS.contains(registryId);
    }

    static boolean shouldProcessExplosion(boolean serverThread, boolean sourceInLevel,
            boolean exactScopedNativeCall, String sourceRegistryId) {
        return serverThread && sourceInLevel &&
                (exactScopedNativeCall || recognizesSourceId(sourceRegistryId));
    }

    static Actor selectSourceAuthor(net.minecraft.nbt.CompoundTag tag, Actor nativeOwner,
                                    boolean nativeOwnerConfirmed) {
        boolean hasCmiAttribution = tag != null && (tag.contains("cmiOwner") || tag.contains("cmiIff") ||
                tag.contains("cmiPlatform") || tag.contains("cmiLaunchAttributionVersion"));
        if (!hasCmiAttribution) return nativeOwnerConfirmed ? nativeOwner : null;

        // Once any CMI provenance field is present, a partial or unknown tuple is contradictory
        // evidence. Never reconstruct launch identity from the platform's current owner.
        Actor historical = CombatServices.projectileAuthor(tag);
        if (historical == null) return null;
        if (nativeOwnerConfirmed && (nativeOwner == null || nativeOwner.owner() == null ||
                !historical.owner().equals(nativeOwner.owner()))) return null;
        return historical;
    }

    static boolean shouldRestrictEntity(boolean sourceIdentityConfirmed, boolean self, boolean playerTarget,
                                        boolean targetResolvable, boolean combatAuthorized,
                                        boolean protectedForUnknownSource) {
        if (self) return false;
        return sourceIdentityConfirmed
                ? !targetResolvable || !combatAuthorized
                : playerTarget || protectedForUnknownSource;
    }

    static boolean preserveOnEntityBudgetOverflow(boolean self) {
        return self;
    }

    /** Later than Architectury's HIGH-priority bridge, which dispatches FTB Chunks' explosion filter. */
    public static void onDetonate(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event) {
        if (event == null || !(event.getLevel() instanceof ServerLevel level) ||
                level.getServer() == null || !level.getServer().isSameThread()) return;

        Entity source = event.getExplosion().getDirectSourceEntity();
        var explosion = event.getExplosion();
        boolean scopedWarium = WariumWorldMutationProtection.isCurrentWariumExplosion(level, explosion);
        boolean scopedAirWar = WariumWorldMutationProtection.isCurrentAirWarExplosion(level, explosion);
        boolean scopedWarnautics = WarnauticsEffectProtection.isCurrentExplosion(level, explosion);
        if (!shouldProcessExplosion(true, source == null || source.level() == level,
                scopedWarium || scopedAirWar || scopedWarnautics,
                source == null ? null : registryId(source))) return;

        Actor author = scopedWarium
                ? WariumWorldMutationProtection.currentExplosionAuthor(level, explosion)
                : confirmedAuthor(level, source);
        Map<Long, FtbTerritoryAdapter.Territory> territoryByChunk = new HashMap<>();
        restrictBlocks(level, event, territoryByChunk);
        restrictEntities(level, event, source, author, territoryByChunk);
    }

    private static String registryId(Entity entity) {
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key == null ? null : key.toString();
    }

    /** Accept only complete CMI launch attribution or the native owner of a Projectile. */
    static Actor confirmedAuthor(ServerLevel level, Entity source) {
        try {
            var tag = source.getPersistentData();
            Actor nativeOwner = null;
            boolean nativeOwnerConfirmed = false;
            if (source instanceof Projectile projectile && projectile.getOwner() != null) {
                nativeOwner = CombatServices.actor(level, projectile.getOwner());
                nativeOwnerConfirmed = CombatServices.identityConfirmed(level, nativeOwner);
            }
            Actor actor = selectSourceAuthor(tag, nativeOwner, nativeOwnerConfirmed);
            return CombatServices.identityConfirmed(level, actor) ? actor : null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private static void restrictBlocks(ServerLevel level,
            net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event,
            Map<Long, FtbTerritoryAdapter.Territory> territoryByChunk) {
        var affected = event.getAffectedBlocks();
        if (affected.size() > MAX_BLOCKS) {
            // The event list already contains the effects retained by prior protection handlers.
            affected.clear();
            return;
        }
        var iterator = affected.iterator();
        while (iterator.hasNext()) {
            BlockPos block = iterator.next();
            if (protectedPosition(level, block, territoryByChunk)) iterator.remove();
        }
    }

    private static void restrictEntities(ServerLevel level,
            net.neoforged.neoforge.event.level.ExplosionEvent.Detonate event,
            Entity source, Actor author,
            Map<Long, FtbTerritoryAdapter.Territory> territoryByChunk) {
        var affected = event.getAffectedEntities();
        if (affected.size() > MAX_ENTITIES) {
            // Fail closed for this source-scoped effect list, without discarding entities from the world.
            affected.removeIf(target -> target == null || !preserveOnEntityBudgetOverflow(target == source));
            return;
        }
        var iterator = affected.iterator();
        while (iterator.hasNext()) {
            Entity target = iterator.next();
            if (target == null) {
                iterator.remove();
                continue;
            }
            if (target == source) continue;
            boolean resolvable = false;
            boolean combatAuthorized = false;
            boolean protectedForUnknownSource = true;
            if (author != null) {
                try {
                    if (target.isAlive() && target.level() == level &&
                            level.getEntity(target.getUUID()) == target) {
                        var contact = CombatServices.resolve(level,
                                new TargetId(TargetId.Kind.ENTITY, target.getUUID()));
                        resolvable = contact.isPresent();
                        combatAuthorized = resolvable && CombatServices.canEngage(level, author, contact.get());
                    }
                } catch (RuntimeException unavailable) {
                    combatAuthorized = false;
                }
            } else {
                protectedForUnknownSource = target.level() != level ||
                        target instanceof net.minecraft.world.entity.player.Player ||
                        protectedPosition(level, FtbTerritoryAdapter.validatedBlockPos(target.position(),
                                level.getMinBuildHeight(), level.getMaxBuildHeight()), territoryByChunk);
            }
            if (shouldRestrictEntity(author != null, false,
                    target instanceof net.minecraft.world.entity.player.Player, resolvable,
                    combatAuthorized, protectedForUnknownSource)) iterator.remove();
        }
    }

    static boolean protectedPosition(ServerLevel level, BlockPos block,
            Map<Long, FtbTerritoryAdapter.Territory> territoryByChunk) {
        if (block == null || block.getY() < level.getMinBuildHeight() ||
                block.getY() >= level.getMaxBuildHeight() || !level.getWorldBorder().isWithinBounds(block) ||
                !level.hasChunkAt(block)) return true;
        try {
            // Cycle 09 owns Sable execution. Never treat PlotGrid coordinates as free land.
            if (CombatServices.sableSubLevelAt(level, block) != null) return true;
            long key = new ChunkPos(block).toLong();
            FtbTerritoryAdapter.Territory territory = territoryByChunk.get(key);
            if (territory == null) {
                if (territoryByChunk.size() >= MAX_TERRITORY_CHUNKS)
                    return FtbTerritoryAdapter.protectsNativeExplosion(null, false);
                territory = FtbTerritoryAdapter.resolve(level, block, null);
                territoryByChunk.put(key, territory);
            }
            boolean mineColoniesProtected = net.neoforged.fml.ModList.get().isLoaded("minecolonies") &&
                    com.minecolonies.api.colony.IColonyManager.getInstance().isCoordinateInAnyColony(level, block);
            return FtbTerritoryAdapter.protectsNativeExplosion(territory, mineColoniesProtected);
        } catch (RuntimeException unavailable) {
            return true;
        }
    }
}
