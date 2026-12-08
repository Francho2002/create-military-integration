package local.cmi.core;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Synchronized, hard-capped rate limiter for short-lived warning keys. */
public final class BoundedWarningLimiter<K> {
    private final int capacity;
    private final long intervalMillis;
    private final long retentionMillis;
    private final Map<K, Long> lastAccepted = new HashMap<>();

    public BoundedWarningLimiter(int capacity, long intervalMillis) {
        if (capacity <= 0 || intervalMillis <= 0 || intervalMillis > Long.MAX_VALUE / 2)
            throw new IllegalArgumentException("warning limiter bounds must be positive and finite");
        this.capacity = capacity;
        this.intervalMillis = intervalMillis;
        this.retentionMillis = intervalMillis * 2;
    }

    /** Rejects new keys while full; an existing key may refresh only after its interval. */
    public synchronized boolean tryAcquire(K key, long nowMillis) {
        if (key == null) return false;
        Iterator<Map.Entry<K, Long>> iterator = lastAccepted.entrySet().iterator();
        while (iterator.hasNext()) {
            Long accepted = iterator.next().getValue();
            if (accepted != null && nowMillis >= accepted && nowMillis - accepted >= retentionMillis)
                iterator.remove();
        }

        Long previous = lastAccepted.get(key);
        if (previous != null && (nowMillis < previous || nowMillis - previous < intervalMillis)) return false;
        if (previous == null && lastAccepted.size() >= capacity) return false;
        lastAccepted.put(key, nowMillis);
        return lastAccepted.size() <= capacity;
    }

    public synchronized int size() { return lastAccepted.size(); }
    public synchronized void clear() { lastAccepted.clear(); }
}
