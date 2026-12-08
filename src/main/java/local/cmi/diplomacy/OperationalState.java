package local.cmi.diplomacy;

/** Contextual operating status. HOSTILE_INTRUDER is temporary and is never persisted as diplomacy. */
public enum OperationalState {
    FRIENDLY,
    NEUTRAL,
    HOSTILE_INTRUDER,
    ENEMY,
    UNKNOWN
}
