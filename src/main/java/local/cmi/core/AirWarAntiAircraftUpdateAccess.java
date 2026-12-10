package local.cmi.core;

import java.util.List;
import net.minecraft.core.BlockPos;

/** Read-only packet fields exposed by the exact optional Air War filter-update payload. */
public interface AirWarAntiAircraftUpdateAccess {
    BlockPos cmi$position();
    List<String> cmi$targets();
}
