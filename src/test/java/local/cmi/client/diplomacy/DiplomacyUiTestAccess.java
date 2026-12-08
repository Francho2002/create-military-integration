package local.cmi.client.diplomacy;

import java.util.UUID;
import local.cmi.core.Relation;
import local.cmi.diplomacy.network.FtbDiplomacyPayloads;

/** Test bridge to deterministic client lifecycle/layout policies used by production. */
public final class DiplomacyUiTestAccess {
    private DiplomacyUiTestAccess() {}

    public static boolean acceptsSnapshot(long session, UUID team, int latestSnapshot,
                                           FtbDiplomacyPayloads.SnapshotResponse response) {
        return FtbDiplomacyClient.acceptsSnapshot(session, team, latestSnapshot, response);
    }

    public static boolean acceptsChange(long session, UUID team, int pending,
                                        FtbDiplomacyPayloads.ChangeResult response) {
        return FtbDiplomacyClient.acceptsChangeResult(session, team, pending, response);
    }

    public static boolean canStartChange(int pending) { return FtbDiplomacyClient.canStartChange(pending); }
    public static boolean refreshDue(int ticks, boolean pending) { return DiplomacyScreen.refreshDue(ticks, pending); }
    public static boolean requestTimedOut(int ticks) { return DiplomacyScreen.requestTimedOut(ticks); }
    public static int pageForIndex(int selectedIndex, int rows) { return DiplomacyScreen.pageForIndex(selectedIndex, rows); }
    public static String relationKey(Relation relation) { return DiplomacyScreen.relationKey(relation); }
    public static String requestKey(FtbDiplomacyPayloads.TeamEntry entry) { return DiplomacyScreen.requestKey(entry); }

    /** compact, listTop, rowHeight, rowStep, rows, detailsY, actionY, resultY, resultHeight, navY, navHeight */
    public static int[] layout(int width, int height) {
        DiplomacyScreen.Layout layout = DiplomacyScreen.calculateLayout(width, height);
        return new int[]{layout.compact() ? 1 : 0, layout.listTop(), layout.rowHeight(), layout.rowStep(),
                layout.rowsPerPage(), layout.detailsY(), layout.actionY(), layout.resultY(),
                layout.resultHeight(), layout.navY(), layout.navHeight()};
    }
}
