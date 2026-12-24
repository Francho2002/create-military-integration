package local.cmi.diplomacy.network;

import java.util.ArrayList;
import java.util.List;
import local.cmi.CreateMilitaryIntegration;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Read-only, bounded colony markers. No FTB claims or owner identifiers are sent to the client. */
public final class ColonyMapPayloads {
    public static final int MAX_MARKERS = 256;
    public static final int MAX_BOUNDARY_CHUNKS = 8192;
    public static final int NORTH = 1, EAST = 2, SOUTH = 4, WEST = 8;
    private ColonyMapPayloads() {}

    public record Request() implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(id("colony_map_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC =
                StreamCodec.of((buf, value) -> {}, buf -> new Request());
        @Override public Type<Request> type() { return TYPE; }
    }

    public record Marker(int id, String name, BlockPos center) {
        public Marker {
            if (id <= 0 || name == null || name.isBlank() || name.length() > 64 || center == null)
                throw new IllegalArgumentException("Invalid colony marker");
            center = center.immutable();
        }
    }

    /** Edges are native chunk edges, not FTB claims. */
    public record Boundary(int colony, int x, int z, int edges) {
        public Boundary {
            if (colony <= 0 || Math.abs((long)x) > 1_875_000 || Math.abs((long)z) > 1_875_000 ||
                    edges <= 0 || (edges & ~15) != 0) throw new IllegalArgumentException("Invalid colony boundary");
        }
    }

    public record Response(ResourceLocation dimension, List<Marker> markers, List<Boundary> boundaries,
                           boolean complete) implements CustomPacketPayload {
        public static final Type<Response> TYPE = new Type<>(id("colony_map_response"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Response> CODEC = StreamCodec.of(
                (buf, value) -> value.write(buf), Response::read);
        public Response {
            if (dimension == null || markers == null || markers.size() > MAX_MARKERS || boundaries == null ||
                    boundaries.size() > MAX_BOUNDARY_CHUNKS || !complete && !boundaries.isEmpty())
                throw new IllegalArgumentException("Invalid colony map response");
            markers = List.copyOf(markers);
            boundaries = List.copyOf(boundaries);
        }
        public Response(ResourceLocation dimension, List<Marker> markers) { this(dimension, markers, List.of(), true); }
        @Override public Type<Response> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeResourceLocation(dimension);
            buf.writeVarInt(markers.size());
            for (Marker marker : markers) {
                buf.writeVarInt(marker.id());
                buf.writeUtf(marker.name(), 64);
                buf.writeBlockPos(marker.center());
            }
            buf.writeBoolean(complete);
            buf.writeVarInt(boundaries.size());
            for (var edge : boundaries) {
                buf.writeVarInt(edge.colony()); buf.writeInt(edge.x()); buf.writeInt(edge.z()); buf.writeByte(edge.edges());
            }
        }
        private static Response read(RegistryFriendlyByteBuf buf) {
            ResourceLocation dimension = buf.readResourceLocation();
            int count = buf.readVarInt();
            if (count < 0 || count > MAX_MARKERS) throw new IllegalArgumentException("Invalid colony marker count");
            List<Marker> markers = new ArrayList<>(count);
            for (int i = 0; i < count; i++) markers.add(new Marker(buf.readVarInt(), buf.readUtf(64), buf.readBlockPos()));
            boolean complete = buf.readBoolean();
            int edges = buf.readVarInt();
            if (edges < 0 || edges > MAX_BOUNDARY_CHUNKS) throw new IllegalArgumentException("Invalid boundary count");
            var boundaries = new ArrayList<Boundary>(edges);
            for (int i = 0; i < edges; i++)
                boundaries.add(new Boundary(buf.readVarInt(), buf.readInt(), buf.readInt(), buf.readUnsignedByte()));
            return new Response(dimension, markers, boundaries, complete);
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(CreateMilitaryIntegration.ID, path);
    }
}
