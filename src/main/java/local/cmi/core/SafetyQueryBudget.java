package local.cmi.core;

/** Small deterministic per-operation budget; exhaustion is handled by each caller as unsafe. */
final class SafetyQueryBudget {
    private final int maximum;
    private int used;

    SafetyQueryBudget(int maximum) {
        if (maximum < 0) throw new IllegalArgumentException("maximum must not be negative");
        this.maximum = maximum;
    }

    boolean consume(int units) {
        if (units < 0 || units > maximum - used) return false;
        used += units;
        return true;
    }

    int used() { return used; }
    int remaining() { return maximum - used; }
}
