package local.cmi.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** Bounded, server-thread-only correlation between an item placement result and its later event. */
public final class AirWarPlacementLifecycle<T> {
    public static final int MAX_PENDING = 256;
    public static final long TTL_TICKS = 2;

    public record Key(UUID player, String dimension, long position, String blockId, List<Long> relatedPositions,
                      Object previousComponent, Object component) {
        public Key {
            if (player == null || dimension == null || blockId == null || relatedPositions == null || component == null)
                throw new IllegalArgumentException("incomplete placement identity");
            relatedPositions = List.copyOf(relatedPositions);
        }

        private boolean sameEvent(UUID eventPlayer, String eventDimension, long eventPosition,
                                  String eventBlockId, Object eventComponent) {
            return player.equals(eventPlayer) && dimension.equals(eventDimension) && position == eventPosition &&
                    blockId.equals(eventBlockId) && component == eventComponent;
        }
    }

    private static final class Pending<T> {
        private final Key key;
        private final long createdAtTick;
        private final T value;
        private boolean observed;

        private Pending(Key key, long createdAtTick, T value) {
            this.key = key;
            this.createdAtTick = createdAtTick;
            this.value = value;
        }
    }

    public static final class Confirmation<T> {
        private final Pending<T> pending;
        private boolean consumed;

        private Confirmation(Pending<T> pending) { this.pending = pending; }
    }

    private final Map<UUID, Pending<T>> pending = new LinkedHashMap<>();

    /** Stage only after both the native block write and the enclosing useOn result succeeded. */
    public boolean stage(Key key, long tick, T value, boolean blockWriteSucceeded, boolean useOnAccepted) {
        if (key == null || value == null || tick < 0 || !blockWriteSucceeded || !useOnAccepted ||
                pending.size() >= MAX_PENDING || pending.containsKey(key.player())) return false;
        pending.put(key.player(), new Pending<>(key, tick, value));
        return true;
    }

    /** Match the later event to the same actor, location, block and exact component instances. */
    public Confirmation<T> observe(UUID player, String dimension, long position, String blockId,
                                   Object component, long tick) {
        if (player == null || dimension == null || blockId == null || component == null) return null;
        Pending<T> value = pending.get(player);
        if (value == null || expired(value, tick) || value.observed ||
                !value.key.sameEvent(player, dimension, position, blockId, component)) return null;
        value.observed = true;
        return new Confirmation<>(value);
    }

    /** Consume exactly once after event dispatch and the final world state have been checked. */
    public T complete(Confirmation<T> confirmation, long tick) {
        Pending<T> value = take(confirmation);
        if (value == null || pending.get(value.key.player()) != value || !value.observed || expired(value, tick)) {
            if (value != null) pending.remove(value.key.player(), value);
            return null;
        }
        pending.remove(value.key.player());
        return value.value;
    }

    public boolean isActive(Confirmation<T> confirmation, long tick) {
        return confirmation != null && !confirmation.consumed && confirmation.pending.observed &&
                pending.get(confirmation.pending.key.player()) == confirmation.pending &&
                !expired(confirmation.pending, tick);
    }

    /** Cancel a matched event, exception path, or failed final-world check. */
    public T cancel(Confirmation<T> confirmation) {
        Pending<T> value = take(confirmation);
        if (value == null) return null;
        pending.remove(value.key.player(), value);
        return value.value;
    }

    /** Expire an event that never arrived while processing this player's existing tick callback. */
    public T expire(UUID player, long tick) {
        Pending<T> value = player == null ? null : pending.get(player);
        if (value == null || !expired(value, tick)) return null;
        pending.remove(player, value);
        return value.value;
    }

    public T remove(UUID player, T expected) {
        Pending<T> value = player == null ? null : pending.get(player);
        if (value == null || value.value != expected) return null;
        pending.remove(player, value);
        return value.value;
    }

    /** Revoke pending candidates on logout, chunk/level unload, or other lifecycle invalidation. */
    public List<T> removeIf(Predicate<Key> predicate) {
        if (predicate == null || pending.isEmpty()) return List.of();
        List<T> removed = new ArrayList<>();
        pending.entrySet().removeIf(entry -> {
            if (!predicate.test(entry.getValue().key)) return false;
            removed.add(entry.getValue().value);
            return true;
        });
        return List.copyOf(removed);
    }

    public List<T> clear() {
        if (pending.isEmpty()) return List.of();
        List<T> removed = pending.values().stream().map(value -> value.value).toList();
        pending.clear();
        return removed;
    }

    public int size() { return pending.size(); }

    private Pending<T> take(Confirmation<T> confirmation) {
        if (confirmation == null || confirmation.consumed) return null;
        confirmation.consumed = true;
        return confirmation.pending;
    }

    private static boolean expired(Pending<?> value, long tick) {
        return tick < value.createdAtTick || tick - value.createdAtTick > TTL_TICKS;
    }
}
