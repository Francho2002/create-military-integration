package local.cmi.diplomacy;

import com.minecolonies.api.blocks.AbstractBlockHut;
import com.minecolonies.api.colony.permissions.Action;
import com.minecolonies.core.blocks.BlockDecorationController;
import local.cmi.core.MountedBlockReference;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Additional restrictions on native player edits; never uncancels another mod's event. */
public final class MineColoniesEditProtection {
    private static final int MAX_PLACEMENT_SNAPSHOTS = 128;

    private MineColoniesEditProtection() {}

    /** Match the native hut-access permission without interfering with other block interactions. */
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getUseBlock() == TriState.FALSE ||
                !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player) ||
                !MountedBlockReference.isPhysicalWorldPosition(level, event.getPos()) ||
                !(level.getBlockState(event.getPos()).getBlock() instanceof AbstractBlockHut)) return;
        if (!MineColoniesTerritory.allowsNativeEdit(level, event.getPos(), player, Action.ACCESS_HUTS, event.getHand()))
            event.setCanceled(true);
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level) ||
                !(event.getPlayer() instanceof ServerPlayer player)) return;
        // Plot storage is not a physical colony position. Leave its native handling untouched.
        if (!MountedBlockReference.isPhysicalWorldPosition(level, event.getPos())) return;
        Action action = event.getState().getBlock() instanceof AbstractBlockHut ||
                event.getState().getBlock() instanceof BlockDecorationController ? Action.BREAK_HUTS : Action.BREAK_BLOCKS;
        if (!MineColoniesTerritory.allowsNativeEdit(level, event.getPos(), player, action)) event.setCanceled(true);
    }

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level) ||
                !(event.getEntity() instanceof ServerPlayer player)) return;
        if (!MountedBlockReference.isPhysicalWorldPosition(level, event.getPos())) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            var snapshots = multi.getReplacedBlockSnapshots();
            if (snapshots.size() > MAX_PLACEMENT_SNAPSHOTS) {
                event.setCanceled(true);
                return;
            }
            for (var snapshot : snapshots) {
                if (snapshot.getLevel() != level || !allowsPlace(level, snapshot.getPos(), player, snapshot.getCurrentState())) {
                    event.setCanceled(true);
                    return;
                }
            }
        } else if (!allowsPlace(level, event.getPos(), player, event.getPlacedBlock())) {
            event.setCanceled(true);
        }
    }

    private static boolean allowsPlace(ServerLevel level, net.minecraft.core.BlockPos pos, ServerPlayer player, BlockState state) {
        Action action = state.getBlock() instanceof AbstractBlockHut ? Action.PLACE_HUTS : Action.PLACE_BLOCKS;
        return MineColoniesTerritory.allowsNativeEdit(level, pos, player, action);
    }
}
