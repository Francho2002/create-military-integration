package local.cmi.diplomacy;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.claim.IChunkClaimData;
import com.minecolonies.api.colony.permissions.ColonyPlayer;
import com.minecolonies.api.colony.permissions.IPermissions;
import com.minecolonies.api.colony.permissions.Rank;
import io.netty.buffer.Unpooled;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import local.cmi.core.ColonyReaccreditationRegression;
import local.cmi.core.Relation;
import local.cmi.diplomacy.network.ColonyMapPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public final class MineColoniesTerritoryRegression {
    private static final UUID OWNER = new UUID(1, 2), TEAM = new UUID(3, 4), OTHER = new UUID(5, 6);
    private static int assertions;

    public static void main(String[] args) {
        nativeClaims();
        nativeIdentity();
        diplomacyAndOverlap();
        mapPayload();
        ColonyReaccreditationRegression.run();
        System.out.println("MineColonies territory regression passed: " + assertions + " assertions plus reaccreditation");
    }

    private static void nativeClaims() {
        check(MineColoniesTerritory.claimStatus(null) == MineColoniesTerritory.Status.UNCLAIMED);
        check(MineColoniesTerritory.claimStatus(claim(7, List.of(7), Map.of())) == MineColoniesTerritory.Status.CLAIMED);
        check(MineColoniesTerritory.claimStatus(claim(7, List.of(), Map.of(7, Set.of(BlockPos.ZERO)))) ==
                MineColoniesTerritory.Status.CLAIMED);
        check(MineColoniesTerritory.claimStatus(claim(7, List.of(7, 8), Map.of())) == MineColoniesTerritory.Status.UNKNOWN);
        check(MineColoniesTerritory.claimStatus(claim(7, List.of(7), Map.of(8, Set.of(BlockPos.ZERO)))) ==
                MineColoniesTerritory.Status.UNKNOWN);
        check(MineColoniesTerritory.claimStatus(claim(0, List.of(7), Map.of())) == MineColoniesTerritory.Status.UNKNOWN);
        check(MineColoniesTerritory.claimStatus(claim(7, List.of(), Map.of())) == MineColoniesTerritory.Status.UNKNOWN);
        check(MineColoniesTerritory.blocks(MineColoniesTerritory.Status.UNKNOWN));
        check(!MineColoniesTerritory.blocks(MineColoniesTerritory.Status.UNCLAIMED));
    }

    private static IChunkClaimData claim(int owner, List<Integer> claims, Map<Integer, Set<BlockPos>> buildings) {
        return proxy(IChunkClaimData.class, (self, method, args) -> switch (method.getName()) {
            case "getOwningColony" -> owner;
            case "getStaticClaimColonies" -> claims;
            case "getAllClaimingBuildings" -> buildings;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static void nativeIdentity() {
        Rank rank = new Rank(0, "owner", false);
        ColonyPlayer owner = new ColonyPlayer(OWNER, "owner", rank);
        var currentOwner = new AtomicReference<>(OWNER);
        var currentPlayers = new AtomicReference<>(Set.of(owner));
        IPermissions permissions = proxy(IPermissions.class, (self, method, args) -> switch (method.getName()) {
            case "getOwnerEntry" -> Map.entry(OWNER, owner);
            case "getOwner" -> currentOwner.get();
            case "getRankOwner" -> rank;
            case "getPlayersByRank" -> currentPlayers.get();
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IColony colony = proxy(IColony.class, (self, method, args) -> switch (method.getName()) {
            case "isRemote" -> false;
            case "getID" -> 7;
            case "getDimension" -> Level.OVERWORLD;
            case "getName" -> "  North\nTown  ";
            case "getCenter" -> new BlockPos(10, 64, -20);
            case "getPermissions" -> permissions;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        var team = new AtomicReference<>(TEAM);
        var first = MineColoniesTerritory.identity(colony, Level.OVERWORLD, ignored -> team.get());
        check(first != null && first.id() == 7 && first.owner().equals(OWNER) && first.ownerTeam().equals(TEAM));
        check(first.name().equals("NorthTown"));
        team.set(OTHER);
        var changed = MineColoniesTerritory.identity(colony, Level.OVERWORLD, ignored -> team.get());
        check(changed != null && changed.ownerTeam().equals(OTHER) && !MineColoniesTerritory.sameIdentity(first, changed));
        check(MineColoniesTerritory.identity(colony, Level.NETHER, ignored -> TEAM) == null);
        check(MineColoniesTerritory.identity(colony, Level.OVERWORLD, ignored -> null).ownerTeam() == null);
        currentOwner.set(OTHER);
        check(MineColoniesTerritory.identity(colony, Level.OVERWORLD, ignored -> TEAM) == null);
        currentOwner.set(OWNER);
        currentPlayers.set(Set.of(owner, new ColonyPlayer(OTHER, "other", rank)));
        check(MineColoniesTerritory.identity(colony, Level.OVERWORLD, ignored -> TEAM) == null);
        check(MineColoniesTerritory.safeName("§\n") == null);
        check(MineColoniesTerritory.safeName("x".repeat(90)).length() == 64);
    }

    private static void diplomacyAndOverlap() {
        var colony = new MineColoniesTerritory.Colony(Level.OVERWORLD, 7, "North", OWNER, TEAM, BlockPos.ZERO);
        var neutral = pair(OTHER, TEAM, Relation.NEUTRAL, Relation.NEUTRAL, false, false, false, false, false);
        var hostile = pair(OTHER, TEAM, Relation.ENEMY, Relation.NEUTRAL, true, false, false, false, false);
        var incoming = pair(OTHER, TEAM, Relation.NEUTRAL, Relation.ENEMY, false, true, false, false, false);
        var war = pair(OTHER, TEAM, Relation.ENEMY, Relation.ENEMY, true, true, true, false, false);
        var conflict = pair(OTHER, TEAM, Relation.FRIEND, Relation.NEUTRAL, false, false, false, false, true);
        var warning = FtbDiplomacyProperties.TerritorialPolicy.WARNING;
        check(MineColoniesTerritory.classifyOperational(colony, neutral, warning) == OperationalState.NEUTRAL);
        check(MineColoniesTerritory.administrativeDiplomacyAllows(OperationalState.NEUTRAL, neutral));
        check(MineColoniesTerritory.classifyOperational(colony, hostile, warning) == OperationalState.HOSTILE_INTRUDER);
        check(MineColoniesTerritory.classifyOperational(colony, hostile,
                FtbDiplomacyProperties.TerritorialPolicy.OPEN) == OperationalState.NEUTRAL);
        check(!MineColoniesTerritory.administrativeDiplomacyAllows(OperationalState.NEUTRAL, hostile));
        check(!MineColoniesTerritory.administrativeDiplomacyAllows(OperationalState.NEUTRAL, incoming));
        check(MineColoniesTerritory.classifyOperational(colony, war, warning) == OperationalState.ENEMY);
        check(!MineColoniesTerritory.administrativeDiplomacyAllows(OperationalState.ENEMY, war));
        check(MineColoniesTerritory.classifyOperational(colony, conflict, warning) == OperationalState.UNKNOWN);
        check(MineColoniesTerritory.classifyOperational(colony,
                pair(OTHER, OTHER, Relation.FRIEND, Relation.FRIEND, false, false, false, true, false), warning) ==
                OperationalState.UNKNOWN);
        check(MineColoniesTerritory.classifyOperational(colony,
                pair(null, null, Relation.FRIEND, Relation.FRIEND, false, false, false, true, false), warning) ==
                OperationalState.FRIENDLY);
        check(MineColoniesTerritory.compatibleOverlap(FtbTerritoryAdapter.Status.UNCLAIMED, null, TEAM));
        check(MineColoniesTerritory.compatibleOverlap(FtbTerritoryAdapter.Status.CLAIMED, TEAM, TEAM));
        check(!MineColoniesTerritory.compatibleOverlap(FtbTerritoryAdapter.Status.CLAIMED, OTHER, TEAM));
        check(!MineColoniesTerritory.compatibleOverlap(FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN, null, TEAM));
        check(!MineColoniesTerritory.compatibleOverlap(FtbTerritoryAdapter.Status.UNCLAIMED, null, null));
        check(MineColoniesTerritory.permitsEdit(OperationalState.NEUTRAL, neutral, true, true, true, true));
        check(!MineColoniesTerritory.permitsEdit(OperationalState.NEUTRAL, neutral, false, true, true, true));
        check(!MineColoniesTerritory.permitsEdit(OperationalState.NEUTRAL, neutral, true, false, true, true));
        check(!MineColoniesTerritory.permitsEdit(OperationalState.NEUTRAL, neutral, true, true, false, true));
        check(!MineColoniesTerritory.permitsEdit(OperationalState.NEUTRAL, neutral, true, true, true, false));
        check(!MineColoniesTerritory.permitsEdit(OperationalState.NEUTRAL, incoming, true, true, true, true));
    }

    private static FtbDiplomacyAdapter.PairAssessment pair(UUID observer, UUID target, Relation a, Relation b,
            boolean ah, boolean bh, boolean war, boolean same, boolean conflict) {
        return new FtbDiplomacyAdapter.PairAssessment(true, observer, target, a, b, ah, bh, war, same, conflict);
    }

    private static void mapPayload() {
        var marker = new ColonyMapPayloads.Marker(7, "North", new BlockPos(-30, 64, 100));
        var response = new ColonyMapPayloads.Response(ResourceLocation.parse("minecraft:overworld"), List.of(marker));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            ColonyMapPayloads.Response.CODEC.encode(buffer, response);
            check(response.equals(ColonyMapPayloads.Response.CODEC.decode(buffer)));
            buffer.clear();
            buffer.writeResourceLocation(response.dimension());
            buffer.writeVarInt(ColonyMapPayloads.MAX_MARKERS + 1);
            boolean rejected = false;
            try { ColonyMapPayloads.Response.CODEC.decode(buffer); }
            catch (IllegalArgumentException expected) { rejected = true; }
            check(rejected);
        } finally { buffer.release(); }
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private static void check(boolean condition) {
        assertions++;
        if (!condition) throw new AssertionError("MineColonies assertion " + assertions);
    }
}
