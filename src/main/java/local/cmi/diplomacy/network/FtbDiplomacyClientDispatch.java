package local.cmi.diplomacy.network;

import java.util.function.Consumer;

/** Common payload dispatch bridge. Client-only code installs consumers; this class never links GUI classes. */
public final class FtbDiplomacyClientDispatch {
    private static volatile Consumer<FtbDiplomacyPayloads.SnapshotResponse> snapshotHandler;
    private static volatile Consumer<FtbDiplomacyPayloads.ChangeResult> resultHandler;

    private FtbDiplomacyClientDispatch() {}

    public static void install(Consumer<FtbDiplomacyPayloads.SnapshotResponse> snapshot,
                               Consumer<FtbDiplomacyPayloads.ChangeResult> result) {
        snapshotHandler = snapshot;
        resultHandler = result;
    }

    public static void clear() {
        snapshotHandler = null;
        resultHandler = null;
    }

    static void dispatch(FtbDiplomacyPayloads.SnapshotResponse payload) {
        Consumer<FtbDiplomacyPayloads.SnapshotResponse> handler = snapshotHandler;
        if (handler != null) handler.accept(payload);
    }

    static void dispatch(FtbDiplomacyPayloads.ChangeResult payload) {
        Consumer<FtbDiplomacyPayloads.ChangeResult> handler = resultHandler;
        if (handler != null) handler.accept(payload);
    }
}
