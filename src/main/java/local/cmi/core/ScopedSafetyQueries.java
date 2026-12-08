package local.cmi.core;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Per-call read memoization only; never retains identity, permission, or world state between checks. */
final class ScopedSafetyQueries {
    private final Map<BlockPos, Boolean> unprotected = new HashMap<>();
    private final Map<ChunkPos, Boolean> unclaimed = new HashMap<>();
    private final Map<ChunkPos, Boolean> transitUnprotected = new HashMap<>();
    private int protectedReads;
    private int territoryReads;
    private int cacheHits;

    /** Returns false on invalid input or read failure. */
    boolean isUnprotected(BlockPos position, BooleanSupplier read) {
        if (position == null || read == null) return false;
        return read(unprotected, position.immutable(), read, true);
    }

    /** Returns false on invalid input or read failure. */
    boolean isUnclaimed(ChunkPos position, BooleanSupplier read) {
        return read(unclaimed, position, read, false);
    }

    /** Reuses one complete territorial-protection read per physical chunk during one corridor check. */
    boolean isTransitUnprotected(ChunkPos position, BooleanSupplier read) {
        return read(transitUnprotected, position, read, false);
    }

    private <K> boolean read(Map<K, Boolean> cache, K position, BooleanSupplier supplier,
                             boolean protectionRead) {
        if (position == null || supplier == null) return false;
        Boolean cached = cache.get(position);
        if (cached != null) {
            cacheHits++;
            return cached;
        }
        boolean value;
        try {
            value = supplier.getAsBoolean();
        } catch (RuntimeException unavailable) {
            value = false;
        }
        cache.put(position, value);
        if (protectionRead) protectedReads++; else territoryReads++;
        return value;
    }

    int protectedReads() { return protectedReads; }
    int territoryReads() { return territoryReads; }
    int cacheHits() { return cacheHits; }
}
