package local.cmi.core;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import java.util.Optional;
import java.util.UUID;
import local.cmi.diplomacy.MineColoniesTerritory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Administrative references for native colony buildings. These markers never grant permissions. */
public final class LegacyComponentReaccreditation {
    private static final String ID = "cmiColonyAdministrativeId";
    private static final String VERSION = "cmiColonyAdministrativeVersion";
    private static final String COLONY = "cmiColonyAdministrativeColony";
    private static final String DIMENSION = "cmiColonyAdministrativeDimension";
    private static final String POSITION = "cmiColonyAdministrativePosition";
    private static final String OWNER = "cmiColonyAdministrativeOwner";
    private LegacyComponentReaccreditation() {}

    public record Identity(UUID id, int colony, UUID owner, String dimension, long position) {}

    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == TriState.FALSE || event.getUseItem() == TriState.FALSE ||
                event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isCrouching() ||
                !event.getItemStack().isEmpty() || !(event.getLevel() instanceof ServerLevel level) ||
                !(event.getEntity() instanceof ServerPlayer player)) return;
        var pos = event.getPos().immutable();
        if (!MountedBlockReference.isPhysicalWorldPosition(level, pos)) return;
        BlockEntity component = level.getBlockEntity(pos);
        if (!(component instanceof AbstractTileEntityColonyBuilding)) return;
        var server = level.getServer();
        if (server == null || !server.isSameThread()) return;
        server.tell(new TickTask(server.getTickCount() + 1, () -> {
            if (event.isCanceled() || event.getUseBlock() == TriState.FALSE || event.getUseItem() == TriState.FALSE ||
                    !reaccredit(level, player, component)) return;
            player.displayClientMessage(Component.translatable("cmi.legacy_component.reaccredited"), true);
        }));
    }

    static boolean eligible(boolean authenticated, boolean exact, boolean inReach, boolean physical,
            boolean nativeBuildingMatches, boolean colonyOwner, boolean nativeAccess, boolean needsIdentity) {
        return authenticated && exact && inReach && physical && nativeBuildingMatches &&
                colonyOwner && nativeAccess && needsIdentity;
    }

    /** Clear copied bookkeeping after a committed placement, including non-player placements. */
    public static void onPlacement(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level) ||
                level.getServer() == null || !level.getServer().isSameThread() ||
                !level.hasChunkAt(event.getPos())) return;
        var pos = event.getPos().immutable();
        var component = level.getBlockEntity(pos);
        if (!(component instanceof AbstractTileEntityColonyBuilding)) return;
        var block = event.getPlacedBlock().getBlock();
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount() + 1, () -> {
            if (event.isCanceled() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != component ||
                    level.getBlockState(pos).getBlock() != block || component.isRemoved()) return;
            clear(component.getPersistentData());
            component.setChanged();
        }));
    }

    private static void clear(CompoundTag data) {
        data.remove(ID); data.remove(VERSION); data.remove(COLONY);
        data.remove(DIMENSION); data.remove(POSITION); data.remove(OWNER);
    }

    /** Parse bookkeeping only. The caller must independently verify the current native building and owner. */
    static Optional<Identity> read(CompoundTag data) {
        if (data == null || !data.contains(VERSION, Tag.TAG_INT) || data.getInt(VERSION) != 1 ||
                !data.hasUUID(ID) || !data.hasUUID(OWNER) || !data.contains(COLONY, Tag.TAG_INT) ||
                !data.contains(DIMENSION, Tag.TAG_STRING) || !data.contains(POSITION, Tag.TAG_LONG))
            return Optional.empty();
        UUID id = data.getUUID(ID), owner = data.getUUID(OWNER);
        int colony = data.getInt(COLONY);
        String dimension = data.getString(DIMENSION);
        if (id.equals(new UUID(0, 0)) || owner.equals(new UUID(0, 0)) || colony <= 0 || dimension.isBlank())
            return Optional.empty();
        return Optional.of(new Identity(id, colony, owner, dimension, data.getLong(POSITION)));
    }

    static boolean matches(Identity identity, int colony, UUID owner, String dimension, long position) {
        return identity != null && identity.colony() == colony && identity.owner().equals(owner) &&
                identity.dimension().equals(dimension) && identity.position() == position;
    }

    /** Replace only CMI's own fields after an independently authorized native interaction. */
    static boolean writeFresh(CompoundTag data, UUID id, int colony, UUID owner, String dimension, long pos,
                              boolean authorized) {
        if (!authorized || data == null || id == null || id.equals(new UUID(0, 0)) || colony <= 0 ||
                owner == null || owner.equals(new UUID(0, 0)) || dimension == null || dimension.isBlank()) return false;
        clear(data);
        data.putInt(VERSION, 1);
        data.putUUID(ID, id);
        data.putInt(COLONY, colony);
        data.putUUID(OWNER, owner);
        data.putString(DIMENSION, dimension);
        data.putLong(POSITION, pos);
        return true;
    }

    private static MineColoniesTerritory.Colony nativeIdentity(ServerLevel level, BlockEntity component) {
        if (level == null || !(component instanceof AbstractTileEntityColonyBuilding building) ||
                component.getLevel() != level || component.isRemoved()) return null;
        var pos = component.getBlockPos();
        if (!MountedBlockReference.isPhysicalWorldPosition(level, pos) || level.getBlockEntity(pos) != component) return null;
        var identity = MineColoniesTerritory.inspect(level, pos).colony();
        if (identity == null) return null;
        var colony = IColonyManager.getInstance().getColonyByDimension(identity.id(), level.dimension());
        var nativeBuilding = colony == null || colony.getServerBuildingManager() == null ? null :
                colony.getServerBuildingManager().getBuilding(pos);
        return nativeBuilding != null && nativeBuilding == building.getBuilding() && nativeBuilding.getColony() == colony &&
                nativeBuilding.getTileEntity() == building && building.getColony() == colony &&
                pos.equals(nativeBuilding.getPosition()) && building.getColonyId() == identity.id() ? identity : null;
    }

    /** A stored marker is useful only while the independently resolved native building still matches. */
    public static Optional<Identity> current(ServerLevel level, BlockEntity component) {
        try {
            var colony = nativeIdentity(level, component);
            if (colony == null) return Optional.empty();
            String dimension = level.dimension().location().toString();
            long pos = component.getBlockPos().asLong();
            return read(component.getPersistentData()).filter(id -> matches(id, colony.id(), colony.owner(), dimension, pos));
        } catch (RuntimeException | LinkageError unavailable) { return Optional.empty(); }
    }

    public static boolean reaccredit(ServerLevel level, ServerPlayer player, BlockEntity component) {
        if (level == null || player == null || !(component instanceof AbstractTileEntityColonyBuilding) ||
                component.getLevel() != level) return false;
        var pos = component.getBlockPos();
        try {
            var server = level.getServer();
            boolean authenticated = server != null && server.isSameThread() && player.serverLevel() == level &&
                    player.isAlive() && !player.isSpectator() && player.isCrouching() &&
                    player.getMainHandItem().isEmpty() && server.getPlayerList().getPlayer(player.getUUID()) == player;
            boolean physical = authenticated && MountedBlockReference.isPhysicalWorldPosition(level, pos);
            boolean exact = physical && level.getBlockEntity(pos) == component && !component.isRemoved();
            boolean inReach = exact && player.position().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) <= 64.0;
            if (!authenticated || !exact || !inReach) return false;
            var identity = nativeIdentity(level, component);
            if (identity == null || !player.getUUID().equals(identity.owner())) return false;
            String dimension = level.dimension().location().toString();
            boolean needsIdentity = current(level, component).isEmpty();
            boolean nativeAccess = MineColoniesTerritory.allowsAdministration(level, pos, player);
            boolean authorized = eligible(authenticated, exact, inReach, physical, true, true, nativeAccess, needsIdentity);
            if (!writeFresh(component.getPersistentData(), UUID.randomUUID(), identity.id(), identity.owner(),
                    dimension, pos.asLong(), authorized)) return false;
            component.setChanged();
            return true;
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }
}
