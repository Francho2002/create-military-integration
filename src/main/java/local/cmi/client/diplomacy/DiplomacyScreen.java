package local.cmi.client.diplomacy;

import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.Button;
import java.util.List;
import java.util.UUID;
import local.cmi.core.Relation;
import local.cmi.diplomacy.FtbDiplomacyService;
import local.cmi.diplomacy.FtbDiplomacyProperties;
import local.cmi.diplomacy.network.FtbDiplomacyPayloads;
import net.minecraft.network.chat.Component;

/** Responsive FTB Library sub-screen opened from the original FTB Teams page. */
public final class DiplomacyScreen extends BaseScreen {
    private static final int REFRESH_INTERVAL_TICKS = 100;
    private static final int CHANGE_TIMEOUT_TICKS = 200;
    private final UUID openedTeamId;
    private UUID selectedTeamId;
    private long sessionId;
    private long observedRevision = -1;
    private int page;
    private int pendingRequestId;
    private int lastRequestId;
    private int pendingTicks;
    private int ticks;

    public DiplomacyScreen(UUID openedTeamId) { this.openedTeamId = openedTeamId; }

    @Override
    public boolean onInit() {
        setSizeProportional(0.96f, 0.94f);
        sessionId = FtbDiplomacyClient.open(openedTeamId);
        return true;
    }

    @Override
    public void addWidgets() {
        FtbDiplomacyPayloads.SnapshotResponse data = FtbDiplomacyClient.snapshot(sessionId, openedTeamId);
        Layout layout = layout();
        if (layout.compact()) {
            String ownName = data == null ? "" : data.ownTeamName();
            addButton(Component.translatable("cmi.diplomacy.compact_header", Component.literal(ownName)),
                    6, 4, Math.max(1, width - 12), 14, null, false);
        } else {
            addButton(Component.translatable("cmi.diplomacy.title"), 8, 5, Math.max(1, width - 16), 18, null, false);
            if (data != null && data.result() == FtbDiplomacyService.ResultCode.OK)
                addButton(Component.translatable("cmi.diplomacy.team", Component.literal(data.ownTeamName())),
                        8, 26, Math.max(1, width - 16), 18, null, false);
        }

        if (data == null) {
            addButton(Component.translatable("cmi.diplomacy.loading"), 8, layout.listTop(),
                    Math.max(1, width - 16), layout.rowHeight(), null, false);
            addFooter(List.of(), layout, null);
            observedRevision = FtbDiplomacyClient.revision();
            return;
        }
        if (data.result() != FtbDiplomacyService.ResultCode.OK) {
            addButton(Component.translatable(resultKey(data.result())), 8, layout.listTop(),
                    Math.max(1, width - 16), layout.rowHeight(), null, false);
            addFooter(List.of(), layout, null);
            observedRevision = FtbDiplomacyClient.revision();
            return;
        }

        addTerritorialPolicy(data, layout);

        List<FtbDiplomacyPayloads.TeamEntry> teams = data.teams();
        if (selectedTeamId == null || teams.stream().noneMatch(team -> team.teamId().equals(selectedTeamId))) {
            selectedTeamId = teams.isEmpty() ? null : teams.get(0).teamId();
            page = 0;
        }
        int rowsPerPage = layout.rowsPerPage();
        int pages = Math.max(1, (teams.size() + Math.max(1, rowsPerPage) - 1) / Math.max(1, rowsPerPage));
        int selectedIndex = indexOf(teams, selectedTeamId);
        if (selectedIndex >= 0) page = pageForIndex(selectedIndex, rowsPerPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * Math.max(1, rowsPerPage);
        int to = Math.min(teams.size(), from + Math.max(1, rowsPerPage));
        for (int i = from; i < to; i++) {
            FtbDiplomacyPayloads.TeamEntry team = teams.get(i);
            int rowIndex = i - from;
            Component label = Component.translatable("cmi.diplomacy.row", Component.literal(team.name()),
                    Component.translatable(relationKey(team.relation())), Component.translatable(requestKey(team)));
            addButton(label, 8, layout.listTop() + rowIndex * layout.rowStep(), Math.max(1, width - 16),
                    layout.rowHeight(), () -> { selectedTeamId = team.teamId(); refreshWidgets(); }, true);
        }
        if (rowsPerPage == 0 && layout.detailsY() - 3 > layout.listTop()) {
            int resizeHeight = Math.min(layout.rowHeight(), layout.detailsY() - 3 - layout.listTop());
            addButton(Component.translatable("cmi.diplomacy.resize"), 8, layout.listTop(),
                    Math.max(1, width - 16), resizeHeight, null, false);
        }

        FtbDiplomacyPayloads.TeamEntry selected = selected(teams);
        if (selected != null) addDetails(selected, data.canEdit(), layout);
        FtbDiplomacyPayloads.ChangeResult result = lastRequestId == 0 ? null :
                FtbDiplomacyClient.result(sessionId, openedTeamId, lastRequestId);
        addFooter(teams, layout, result);
        observedRevision = FtbDiplomacyClient.revision();
    }

    @Override
    public void tick() {
        super.tick();
        ticks++;
        long revision = FtbDiplomacyClient.revision();
        if (pendingRequestId != 0) {
            FtbDiplomacyPayloads.ChangeResult result = FtbDiplomacyClient.result(sessionId, openedTeamId, pendingRequestId);
            if (result != null) {
                pendingRequestId = 0;
                pendingTicks = 0;
            } else if (requestTimedOut(++pendingTicks)) {
                FtbDiplomacyClient.timeout(sessionId, pendingRequestId);
                pendingRequestId = 0;
                pendingTicks = 0;
            }
        }
        if (refreshDue(ticks, pendingRequestId != 0))
            FtbDiplomacyClient.refresh(sessionId, openedTeamId);
        if (revision != observedRevision || FtbDiplomacyClient.revision() != observedRevision) refreshWidgets();
    }

    @Override
    public void onClosed() {
        FtbDiplomacyClient.close(sessionId);
        super.onClosed();
    }

    private void addDetails(FtbDiplomacyPayloads.TeamEntry team, boolean canEdit, Layout layout) {
        int y = layout.detailsY();
        int lineHeight = layout.detailLineHeight();
        int gap = layout.detailGap();
        addButton(Component.translatable("cmi.diplomacy.effective_relation",
                        Component.translatable(relationKey(team.relation()))),
                8, y, Math.max(1, width - 16), lineHeight, null, false);
        y += lineHeight + gap;
        if (layout.compact()) {
            addButton(Component.translatable("cmi.diplomacy.declarations_compact",
                            Component.translatable(declarationKey(team.ownAlliance(), team.ownHostility())),
                            Component.translatable(declarationKey(team.targetAlliance(), team.targetHostility()))),
                    8, y, Math.max(1, width - 16), lineHeight, null, false);
            y += lineHeight + gap;
            addButton(Component.translatable("cmi.diplomacy.requests", Component.translatable(requestKey(team))),
                    8, y, Math.max(1, width - 16), lineHeight, null, false);
        } else {
            addButton(Component.translatable("cmi.diplomacy.own_declaration",
                            Component.translatable(declarationKey(team.ownAlliance(), team.ownHostility()))),
                    8, y, Math.max(1, width - 16), lineHeight, null, false);
            y += lineHeight + gap;
            addButton(Component.translatable("cmi.diplomacy.requests", Component.translatable(requestKey(team))),
                    8, y, Math.max(1, width - 16), lineHeight, null, false);
            y += lineHeight + gap;
            addButton(Component.translatable("cmi.diplomacy.other_declaration",
                            Component.translatable(declarationKey(team.targetAlliance(), team.targetHostility()))),
                    8, y, Math.max(1, width - 16), lineHeight, null, false);
        }
        addActions(team, canEdit, layout.actionY());
    }

    private void addTerritorialPolicy(FtbDiplomacyPayloads.SnapshotResponse data, Layout layout) {
        FtbDiplomacyProperties.TerritorialPolicy current = data.territorialPolicy();
        boolean editable = data.canEdit() && pendingRequestId == 0;
        String labelKey = editable ? "cmi.diplomacy.policy.cycle" : "cmi.diplomacy.policy.current";
        Runnable action = editable ? () -> submitTerritorialPolicy(current, current.next()) : null;
        int y = layout.compact() ? 20 : 47;
        addButton(Component.translatable(labelKey, Component.translatable(policyKey(current))), 8, y,
                Math.max(1, width - 16), layout.compact() ? 13 : 18, action, editable);
    }

    private void submitTerritorialPolicy(FtbDiplomacyProperties.TerritorialPolicy current,
                                         FtbDiplomacyProperties.TerritorialPolicy requested) {
        if (pendingRequestId != 0 || current == null || requested == null) return;
        int requestId = FtbDiplomacyClient.nextRequestId();
        FtbDiplomacyPayloads.ChangeRequest request = new FtbDiplomacyPayloads.ChangeRequest(sessionId,
                openedTeamId, openedTeamId, FtbDiplomacyService.Operation.SET_TERRITORIAL_POLICY,
                false, false, false, false, requestId, current, requested);
        if (!FtbDiplomacyClient.submit(request)) return;
        pendingRequestId = requestId;
        lastRequestId = requestId;
        pendingTicks = 0;
        refreshWidgets();
    }

    private void addActions(FtbDiplomacyPayloads.TeamEntry team, boolean canEdit, int y) {
        if (!canEdit) {
            addButton(Component.translatable("cmi.diplomacy.read_only"), 8, y, Math.max(1, width - 16), 18, null, false);
            return;
        }
        if (pendingRequestId != 0) {
            addButton(Component.translatable("cmi.diplomacy.awaiting_confirmation"), 8, y,
                    Math.max(1, width - 16), 18, null, false);
            return;
        }
        FtbDiplomacyService.Operation allianceAction;
        String allianceLabel;
        if (team.ownAlliance()) {
            allianceAction = FtbDiplomacyService.Operation.CANCEL_ALLIANCE;
            allianceLabel = team.targetAlliance() ? "cmi.diplomacy.cancel_alliance" : "cmi.diplomacy.cancel_request";
        } else if (team.targetAlliance()) {
            allianceAction = FtbDiplomacyService.Operation.ACCEPT_ALLIANCE;
            allianceLabel = "cmi.diplomacy.accept_alliance";
        } else {
            allianceAction = FtbDiplomacyService.Operation.REQUEST_ALLIANCE;
            allianceLabel = "cmi.diplomacy.request_alliance";
        }
        int gap = 3;
        int each = Math.max(1, (width - 16 - 2 * gap) / 3);
        addButton(Component.translatable(allianceLabel), 8, y, each, 18,
                () -> submit(team, allianceAction), true);
        addButton(Component.translatable(team.ownHostility() ? "cmi.diplomacy.hostility_set" : "cmi.diplomacy.declare_hostility"),
                8 + each + gap, y, each, 18,
                team.ownHostility() ? null : () -> submit(team, FtbDiplomacyService.Operation.DECLARE_HOSTILITY),
                !team.ownHostility());
        addButton(Component.translatable("cmi.diplomacy.set_neutral"), 8 + (each + gap) * 2, y, each, 18,
                team.ownAlliance() || team.ownHostility() ? () -> submit(team, FtbDiplomacyService.Operation.SET_NEUTRAL) : null,
                team.ownAlliance() || team.ownHostility());
    }

    private void addFooter(List<FtbDiplomacyPayloads.TeamEntry> teams, Layout layout,
                           FtbDiplomacyPayloads.ChangeResult result) {
        int navY = layout.navY();
        int gap = 3;
        int buttonWidth = Math.max(1, (width - 16 - 2 * gap) / 3);
        int pending = pendingRequestId;
        addButton(Component.translatable("cmi.diplomacy.previous"), 8, navY, buttonWidth, layout.navHeight(),
                page > 0 ? () -> { page--; selectPage(teams, layout.rowsPerPage()); refreshWidgets(); } : null, page > 0);
        addButton(Component.translatable("cmi.diplomacy.refresh"), 8 + buttonWidth + gap, navY,
                buttonWidth, layout.navHeight(), pending == 0 ? () -> FtbDiplomacyClient.refresh(sessionId, openedTeamId) : null,
                pending == 0);
        int pages = Math.max(1, (teams.size() + Math.max(1, layout.rowsPerPage()) - 1) / Math.max(1, layout.rowsPerPage()));
        addButton(Component.translatable("cmi.diplomacy.page", Math.min(page + 1, pages), pages),
                8 + (buttonWidth + gap) * 2, navY, buttonWidth, layout.navHeight(),
                page + 1 < pages ? () -> { page++; selectPage(teams, layout.rowsPerPage()); refreshWidgets(); } : null,
                page + 1 < pages);
        if (result != null) addButton(Component.translatable(resultKey(result.result())), 8, layout.resultY(),
                Math.max(1, width - 16), layout.resultHeight(), null, false);
        else if (pending != 0) addButton(Component.translatable("cmi.diplomacy.awaiting_confirmation"), 8,
                layout.resultY(), Math.max(1, width - 16), layout.resultHeight(), null, false);
    }

    private void selectPage(List<FtbDiplomacyPayloads.TeamEntry> teams, int rowsPerPage) {
        int rows = Math.max(1, rowsPerPage);
        int index = page * rows;
        selectedTeamId = index < teams.size() ? teams.get(index).teamId() : null;
    }

    private void submit(FtbDiplomacyPayloads.TeamEntry team, FtbDiplomacyService.Operation operation) {
        if (pendingRequestId != 0) return;
        int requestId = FtbDiplomacyClient.nextRequestId();
        FtbDiplomacyPayloads.ChangeRequest request = new FtbDiplomacyPayloads.ChangeRequest(sessionId,
                openedTeamId, team.teamId(), operation, team.ownAlliance(), team.ownHostility(),
                team.targetAlliance(), team.targetHostility(), requestId, null, null);
        if (!FtbDiplomacyClient.submit(request)) return;
        pendingRequestId = requestId;
        lastRequestId = requestId;
        pendingTicks = 0;
        refreshWidgets();
    }

    private void addButton(Component label, int x, int y, int w, int h, Runnable action, boolean enabled) {
        Button button = new Button.Builder(this, mouse -> { if (action != null) action.run(); })
                .withLabel(label).enabledWhen(() -> enabled).build();
        button.setPosAndSize(x, y, Math.max(1, w), Math.max(1, h));
        add(button);
    }

    private FtbDiplomacyPayloads.TeamEntry selected(List<FtbDiplomacyPayloads.TeamEntry> teams) {
        return teams.stream().filter(team -> team.teamId().equals(selectedTeamId)).findFirst().orElse(null);
    }

    private static int indexOf(List<FtbDiplomacyPayloads.TeamEntry> teams, UUID id) {
        if (id == null) return -1;
        for (int i = 0; i < teams.size(); i++) if (teams.get(i).teamId().equals(id)) return i;
        return -1;
    }

    private Layout layout() { return calculateLayout(width, height); }

    static boolean refreshDue(int screenTicks, boolean modificationPending) {
        return screenTicks > 0 && screenTicks % REFRESH_INTERVAL_TICKS == 0 && !modificationPending;
    }

    static boolean requestTimedOut(int pendingTicks) { return pendingTicks >= CHANGE_TIMEOUT_TICKS; }

    static Layout calculateLayout(int width, int height) {
        boolean compact = width < 380 || height < 280;
        int navHeight = compact ? 15 : 18;
        int navY = Math.max(0, height - navHeight - 3);
        int resultHeight = compact ? 13 : 17;
        int resultY = Math.max(0, navY - resultHeight - 2);
        int actionY = Math.max(0, resultY - 3 - (compact ? 18 : 20));
        int detailLineHeight = compact ? 12 : 16;
        int detailGap = compact ? 1 : 2;
        int detailLines = compact ? 3 : 4;
        int detailsHeight = detailLines * detailLineHeight + (detailLines - 1) * detailGap;
        int detailsY = Math.max(0, actionY - 3 - detailsHeight);
        int listTop = compact ? 36 : 69;
        int rowHeight = compact ? 14 : 18;
        int rowStep = compact ? 16 : 20;
        int available = Math.max(0, detailsY - 3 - listTop);
        int rows = available < rowHeight ? 0 : Math.min(12, (available + rowStep - rowHeight) / rowStep);
        return new Layout(compact, listTop, rowHeight, rowStep, Math.max(0, rows), detailsY,
                detailLineHeight, detailGap, actionY, resultY, resultHeight, navY, navHeight);
    }

    static int pageForIndex(int selectedIndex, int rowsPerPage) {
        return selectedIndex < 0 ? 0 : selectedIndex / Math.max(1, rowsPerPage);
    }

    static String relationKey(Relation relation) {
        return switch (relation) {
            case FRIEND -> "cmi.diplomacy.status.ally";
            case NEUTRAL -> "cmi.diplomacy.status.neutral";
            case ENEMY -> "cmi.diplomacy.status.hostile";
            case UNKNOWN -> "cmi.diplomacy.status.unknown";
        };
    }

    static String policyKey(FtbDiplomacyProperties.TerritorialPolicy policy) {
        if (policy == null) return "cmi.diplomacy.policy.warning";
        return "cmi.diplomacy.policy." + policy.name().toLowerCase(java.util.Locale.ROOT);
    }

    static String requestKey(FtbDiplomacyPayloads.TeamEntry team) {
        if (team.contradictory()) return "cmi.diplomacy.request.contradictory";
        if (team.ownAlliance() && !team.targetAlliance()) return "cmi.diplomacy.request.outgoing";
        if (!team.ownAlliance() && team.targetAlliance()) return "cmi.diplomacy.request.incoming";
        if (team.ownAlliance() && team.targetAlliance()) return "cmi.diplomacy.request.reciprocal";
        return "cmi.diplomacy.request.none";
    }

    private static String declarationKey(boolean alliance, boolean hostility) {
        if (alliance && hostility) return "cmi.diplomacy.declaration.contradictory";
        if (alliance) return "cmi.diplomacy.declaration.alliance";
        if (hostility) return "cmi.diplomacy.declaration.hostility";
        return "cmi.diplomacy.declaration.none";
    }

    private static String resultKey(FtbDiplomacyService.ResultCode code) {
        return "cmi.diplomacy.result." + code.name().toLowerCase(java.util.Locale.ROOT);
    }

    record Layout(boolean compact, int listTop, int rowHeight, int rowStep, int rowsPerPage,
                  int detailsY, int detailLineHeight, int detailGap, int actionY,
                  int resultY, int resultHeight, int navY, int navHeight) {}
}
