package local.cmi.diplomacy.network;

/** Common-safe handoff for read-only map data; cleared when the client disconnects. */
public final class ColonyMapClientDispatch {
    private static volatile ColonyMapPayloads.Response snapshot;
    private ColonyMapClientDispatch() {}
    public static void accept(ColonyMapPayloads.Response response) { snapshot = response; }
    public static ColonyMapPayloads.Response snapshot() { return snapshot; }
    public static void clear() { snapshot = null; }
}
