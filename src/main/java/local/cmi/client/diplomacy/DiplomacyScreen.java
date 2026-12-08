package local.cmi.client.diplomacy;

import dev.ftb.mods.ftblibrary.ui.BaseScreen;
import dev.ftb.mods.ftblibrary.ui.Button;
import java.util.List;
import java.util.UUID;
import local.cmi.core.Relation;
import local.cmi.diplomacy.FtbDiplomacyService;
import local.cmi.diplomacy.network.FtbDiplomacyPayloads;
import net.minecraft.network.chat.Component;

/** FTB Library sub-screen opened from MyTeamScreen; edits only one target relation per request. */
public final class DiplomacyScreen extends BaseScreen {
    private static final int PAGE_ROWS = 6;
    private final UUID openedTeamId;
    private UUID selectedTeamId;
    private int page;
    private long observedRevision = -1;
    private int pendingRequestId;

    public DiplomacyScreen(UUID openedTeamId) {
        this.openedTeamId = openedTeamId;
    }

    @Override
    public boolean onInit() {
        setSizeProportional(0.86f, 0.84f);
        FtbDiplomacyClient.open(openedTeamId);
        return true;
    }

    @Override
    public void addWidgets() {
        FtbDiplomacyPayloads.SnapshotResponse data = FtbDiplomacyClient.snapshot(openedTeamId);
        addButton(Component.translatable("cmi.diplomacy.title"), 8, 5, width - 16, 18, null, false);

        if (data == null) {
            addButton(Component.translatable("cmi.diplomacy.loading"), 8, 28, width - 16, 18, null, false);
            addNavigation(List.of());
            observedRevision = FtbDiplomacyClient.revision();
            return;
        }
        if (data.result() != FtbDiplomacyService.ResultCode.OK) {
            addButton(Component.translatable(resultKey(data.result())), 8, 28, width - 16, 24, null, false);
            addNavigation(List.of());
            observedRevision = FtbDiplomacyClient.revision();
            return;
        }

        addButton(Component.translatable("cmi.diplomacy.team", Component.literal(data.ownTeamName())),
                8, 26, width - 16, 18, null, false);
        List<FtbDiplomacyPayloads.TeamEntry> teams = data.teams();
        if (selectedTeamId == null || teams.stream().noneMatch(team -> team.teamId().equals(selectedTeamId)))
            selectedTeamId = teams.isEmpty() ? null : teams.get(0).teamId();
        int pages = Math.max(1, (teams.size() + PAGE_ROWS - 1) / PAGE_ROWS);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * PAGE_ROWS;
        int to = Math.min(teams.size(), from + PAGE_ROWS);
        for (int i = from; i < to; i++) {
            FtbDiplomacyPayloads.TeamEntry team = teams.get(i);
            Component status = Component.translatable(statusKey(team));
            Component label = Component.translatable("cmi.diplomacy.row", Component.literal(team.name()), status);
            int row = i - from;
            addButton(label, 8, 49 + row * 20, width - 16, 18,
                    () -> { selectedTeamId = team.teamId(); refreshWidgets(); }, true);
        }

        FtbDiplomacyPayloads.TeamEntry selected = selected(teams);
        int detailsY = 49 + PAGE_ROWS * 20 + 1;
        if (selected != null) {
            addButton(Component.translatable("cmi.diplomacy.effective_relation",
                            Component.translatable(statusKey(selected))),
                    8, detailsY, width - 16, 17, null, false);
            addButton(Component.translatable("cmi.diplomacy.own_declaration",
                            Component.translatable(declarationKey(selected.ownAlliance(), selected.ownHostility()))),
                    8, detailsY + 18, width - 16, 17, null, false);
            addButton(Component.translatable("cmi.diplomacy.requests",
                            Component.translatable(requestKey(selected))),
                    8, detailsY + 36, width - 16, 17, null, false);
            addButton(Component.translatable("cmi.diplomacy.other_declaration",
                            Component.translatable(declarationKey(selected.targetAlliance(), selected.targetHostility()))),
                    8, detailsY + 54, width - 16, 17, null, false);
            addActions(selected, data.canEdit(), detailsY + 77);
        }
        addNavigation(teams);
        FtbDiplomacyPayloads.ChangeResult result = pendingRequestId == 0 ? null : FtbDiplomacyClient.result(pendingRequestId);
        if (result != null)
            addButton(Component.translatable(resultKey(result.result())), 8, height - 45, width - 16, 17, null, false);
        else if (pendingRequestId != 0)
            addButton(Component.translatable("cmi.diplomacy.awaiting_confirmation"), 8, height - 45, width - 16, 17, null, false);
        observedRevision = FtbDiplomacyClient.revision();
    }

    @Override
    public void tick() {
        super.tick();
        long revision = FtbDiplomacyClient.revision();
        if (revision != observedRevision) refreshWidgets();
    }

    private void addActions(FtbDiplomacyPayloads.TeamEntry team, boolean canEdit, int y) {
        if (!canEdit) {
            addButton(Component.translatable("cmi.diplomacy.read_only"), 8, y, width - 16, 19, null, false);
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
        int each = (width - 16 - 2 * gap) / 3;
        addButton(Component.translatable(allianceLabel), 8, y, each, 20,
                () -> submit(team, allianceAction), true);
        addButton(Component.translatable(team.ownHostility() ? "cmi.diplomacy.hostility_set" : "cmi.diplomacy.declare_hostility"),
                8 + each + gap, y, each, 20,
                team.ownHostility() ? null : () -> submit(team, FtbDiplomacyService.Operation.DECLARE_HOSTILITY),
                !team.ownHostility());
        addButton(Component.translatable("cmi.diplomacy.set_neutral"), 8 + (each + gap) * 2, y, each, 20,
                team.ownAlliance() || team.ownHostility() ? () -> submit(team, FtbDiplomacyService.Operation.SET_NEUTRAL) : null,
                team.ownAlliance() || team.ownHostility());
    }

    private void addNavigation(List<FtbDiplomacyPayloads.TeamEntry> teams) {
        int pages = Math.max(1, (teams.size() + PAGE_ROWS - 1) / PAGE_ROWS);
        int navY = height - 22;
        int half = (width - 22) / 2;
        addButton(Component.translatable("cmi.diplomacy.previous"), 8, navY, half, 18,
                page > 0 ? () -> { page--; refreshWidgets(); } : null, page > 0);
        addButton(Component.translatable("cmi.diplomacy.page", Math.min(page + 1, pages), pages),
                8 + half + 6, navY, half, 18,
                page + 1 < pages ? () -> { page++; refreshWidgets(); } : null, page + 1 < pages);
    }

    private FtbDiplomacyPayloads.TeamEntry selected(List<FtbDiplomacyPayloads.TeamEntry> teams) {
        return teams.stream().filter(team -> team.teamId().equals(selectedTeamId)).findFirst().orElse(null);
    }

    private void submit(FtbDiplomacyPayloads.TeamEntry team, FtbDiplomacyService.Operation operation) {
        int requestId = FtbDiplomacyClient.nextRequestId();
        pendingRequestId = requestId;
        FtbDiplomacyClient.submit(new FtbDiplomacyPayloads.ChangeRequest(openedTeamId, team.teamId(), operation,
                team.ownAlliance(), team.ownHostility(), team.targetAlliance(), team.targetHostility(), requestId));
        refreshWidgets();
    }

    private void addButton(Component label, int x, int y, int w, int h, Runnable action, boolean enabled) {
        Button button = new Button.Builder(this, mouse -> { if (action != null) action.run(); })
                .withLabel(label).enabledWhen(() -> enabled).build();
        button.setPosAndSize(x, y, w, h);
        add(button);
    }

    private static String statusKey(FtbDiplomacyPayloads.TeamEntry team) {
        if (team.contradictory()) return "cmi.diplomacy.status.contradictory";
        if (team.relation() == Relation.UNKNOWN) return "cmi.diplomacy.status.unknown";
        if (team.ownAlliance() && !team.targetAlliance()) return "cmi.diplomacy.status.outgoing";
        if (!team.ownAlliance() && team.targetAlliance()) return "cmi.diplomacy.status.incoming";
        return switch (team.relation()) {
            case FRIEND -> "cmi.diplomacy.status.ally";
            case ENEMY -> "cmi.diplomacy.status.hostile";
            case NEUTRAL -> "cmi.diplomacy.status.neutral";
            case UNKNOWN -> "cmi.diplomacy.status.unknown";
        };
    }

    private static String declarationKey(boolean alliance, boolean hostility) {
        if (alliance && hostility) return "cmi.diplomacy.declaration.contradictory";
        if (alliance) return "cmi.diplomacy.declaration.alliance";
        if (hostility) return "cmi.diplomacy.declaration.hostility";
        return "cmi.diplomacy.declaration.none";
    }

    private static String requestKey(FtbDiplomacyPayloads.TeamEntry team) {
        if (team.ownAlliance() && !team.targetAlliance()) return "cmi.diplomacy.request.outgoing";
        if (!team.ownAlliance() && team.targetAlliance()) return "cmi.diplomacy.request.incoming";
        if (team.ownAlliance() && team.targetAlliance()) return "cmi.diplomacy.request.reciprocal";
        return "cmi.diplomacy.request.none";
    }

    private static String resultKey(FtbDiplomacyService.ResultCode code) {
        return "cmi.diplomacy.result." + code.name().toLowerCase(java.util.Locale.ROOT);
    }
}
