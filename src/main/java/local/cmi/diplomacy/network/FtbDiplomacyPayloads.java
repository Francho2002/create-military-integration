package local.cmi.diplomacy.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import local.cmi.core.Relation;
import local.cmi.diplomacy.FtbDiplomacyService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Bounded, single-operation CMI diplomacy payloads. UUIDs are protocol identifiers and are never rendered. */
public final class FtbDiplomacyPayloads {
    public static final int MAX_TEAMS = FtbDiplomacyService.MAX_VISIBLE_TEAMS;
    public static final int MAX_NAME_CHARS = 64;
    public static final int MAX_REQUEST_ID = 1_000_000;

    private FtbDiplomacyPayloads() {}

    public record SnapshotRequest(UUID openedTeamId) implements CustomPacketPayload {
        public static final Type<SnapshotRequest> TYPE = typedType("snapshot_request");
        public static final StreamCodec<RegistryFriendlyByteBuf, SnapshotRequest> CODEC = StreamCodec.of(
                (buf, value) -> buf.writeUUID(value.openedTeamId()), buf -> new SnapshotRequest(buf.readUUID()));
        public SnapshotRequest { Objects.requireNonNull(openedTeamId); }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record ChangeRequest(UUID openedTeamId, UUID targetTeamId, FtbDiplomacyService.Operation operation,
                                boolean expectedOwnAlliance, boolean expectedOwnHostility,
                                boolean expectedTargetAlliance, boolean expectedTargetHostility,
                                int requestId) implements CustomPacketPayload {
        public static final Type<ChangeRequest> TYPE = typedType("change_request");
        public static final StreamCodec<RegistryFriendlyByteBuf, ChangeRequest> CODEC = StreamCodec.of(
                (buf, value) -> value.write(buf), ChangeRequest::read);
        public ChangeRequest {
            Objects.requireNonNull(openedTeamId);
            Objects.requireNonNull(targetTeamId);
        }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeUUID(openedTeamId);
            buf.writeUUID(targetTeamId);
            buf.writeVarInt(operation == null ? -1 : operation.wireId());
            buf.writeBoolean(expectedOwnAlliance);
            buf.writeBoolean(expectedOwnHostility);
            buf.writeBoolean(expectedTargetAlliance);
            buf.writeBoolean(expectedTargetHostility);
            buf.writeVarInt(requestId);
        }
        private static ChangeRequest read(RegistryFriendlyByteBuf buf) {
            UUID opened = buf.readUUID();
            UUID target = buf.readUUID();
            FtbDiplomacyService.Operation operation = FtbDiplomacyService.Operation.fromWire(buf.readVarInt());
            boolean ownAlliance = buf.readBoolean();
            boolean ownHostility = buf.readBoolean();
            boolean targetAlliance = buf.readBoolean();
            boolean targetHostility = buf.readBoolean();
            int requestId = buf.readVarInt();
            if (requestId < 0 || requestId > MAX_REQUEST_ID) requestId = 0;
            return new ChangeRequest(opened, target, operation, ownAlliance, ownHostility,
                    targetAlliance, targetHostility, requestId);
        }
    }

    public record TeamEntry(UUID teamId, String name, Relation relation,
                            boolean ownAlliance, boolean ownHostility,
                            boolean targetAlliance, boolean targetHostility,
                            boolean contradictory) {
        public TeamEntry {
            Objects.requireNonNull(teamId);
            Objects.requireNonNull(name);
            Objects.requireNonNull(relation);
            if (name.length() > MAX_NAME_CHARS) throw new IllegalArgumentException("Team display name too long");
        }
    }

    public record SnapshotResponse(UUID openedTeamId, FtbDiplomacyService.ResultCode result,
                                   boolean canEdit, String ownTeamName, List<TeamEntry> teams)
            implements CustomPacketPayload {
        public static final Type<SnapshotResponse> TYPE = typedType("snapshot_response");
        public static final StreamCodec<RegistryFriendlyByteBuf, SnapshotResponse> CODEC = StreamCodec.of(
                (buf, value) -> value.write(buf), SnapshotResponse::read);
        public SnapshotResponse {
            Objects.requireNonNull(result);
            ownTeamName = ownTeamName == null ? "" : ownTeamName;
            if (ownTeamName.length() > MAX_NAME_CHARS) throw new IllegalArgumentException("Own team display name too long");
            teams = teams == null ? List.of() : List.copyOf(teams);
            if (teams.size() > MAX_TEAMS) throw new IllegalArgumentException("Too many visible diplomacy teams");
        }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(openedTeamId != null);
            if (openedTeamId != null) buf.writeUUID(openedTeamId);
            buf.writeVarInt(result.ordinal());
            buf.writeBoolean(canEdit);
            buf.writeUtf(ownTeamName, MAX_NAME_CHARS);
            buf.writeVarInt(teams.size());
            for (TeamEntry entry : teams) {
                buf.writeUUID(entry.teamId());
                buf.writeUtf(entry.name(), MAX_NAME_CHARS);
                buf.writeByte(entry.relation().ordinal());
                buf.writeBoolean(entry.ownAlliance());
                buf.writeBoolean(entry.ownHostility());
                buf.writeBoolean(entry.targetAlliance());
                buf.writeBoolean(entry.targetHostility());
                buf.writeBoolean(entry.contradictory());
            }
        }
        private static SnapshotResponse read(RegistryFriendlyByteBuf buf) {
            UUID openedTeam = buf.readBoolean() ? buf.readUUID() : null;
            FtbDiplomacyService.ResultCode result = enumAt(FtbDiplomacyService.ResultCode.values(), buf.readVarInt());
            boolean canEdit = buf.readBoolean();
            String ownName = buf.readUtf(MAX_NAME_CHARS);
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_TEAMS) throw new IllegalArgumentException("Invalid diplomacy team count: " + count);
            List<TeamEntry> teams = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                UUID teamId = buf.readUUID();
                String name = buf.readUtf(MAX_NAME_CHARS);
                Relation relation = enumAt(Relation.values(), buf.readUnsignedByte());
                teams.add(new TeamEntry(teamId, name, relation, buf.readBoolean(), buf.readBoolean(),
                        buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));
            }
            return new SnapshotResponse(openedTeam, result, canEdit, ownName, teams);
        }
    }

    public record ChangeResult(int requestId, FtbDiplomacyService.ResultCode result, UUID openedTeamId)
            implements CustomPacketPayload {
        public static final Type<ChangeResult> TYPE = typedType("change_result");
        public static final StreamCodec<RegistryFriendlyByteBuf, ChangeResult> CODEC = StreamCodec.of(
                (buf, value) -> value.write(buf), ChangeResult::read);
        public ChangeResult { Objects.requireNonNull(result); }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(Math.max(0, Math.min(MAX_REQUEST_ID, requestId)));
            buf.writeVarInt(result.ordinal());
            buf.writeBoolean(openedTeamId != null);
            if (openedTeamId != null) buf.writeUUID(openedTeamId);
        }
        private static ChangeResult read(RegistryFriendlyByteBuf buf) {
            int requestId = buf.readVarInt();
            FtbDiplomacyService.ResultCode result = enumAt(FtbDiplomacyService.ResultCode.values(), buf.readVarInt());
            UUID openedTeam = buf.readBoolean() ? buf.readUUID() : null;
            if (requestId < 0 || requestId > MAX_REQUEST_ID) requestId = 0;
            return new ChangeResult(requestId, result, openedTeam);
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typedType(String path) {
        return CustomPacketPayload.createType("create_military_integration:diplomacy/" + path);
    }

    private static <T> T enumAt(T[] values, int index) {
        if (index < 0 || index >= values.length) throw new IllegalArgumentException("Invalid diplomacy enum id: " + index);
        return values[index];
    }
}
