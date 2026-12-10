package local.cmi.core;

import net.minecraft.world.level.block.entity.BlockEntity;

/** Read-only bridge to the exact Air War menu's currently bound component. */
public interface AirWarAntiAircraftMenuAccess {
    BlockEntity cmi$boundComponent();
}
