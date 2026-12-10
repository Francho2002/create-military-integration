package local.cmi.core;

import java.util.List;
import net.minecraft.core.BlockPos;

/** Narrow bridge to the native controller methods; the Air War class remains optional. */
public interface AirWarRocketDataLinkAccess {
    List<BlockPos> cmi$linkedEngines();
    void cmi$addEngine(BlockPos position);
    void cmi$removeEngine(BlockPos position);
    void cmi$clearEngines();
    void cmi$startAllEngines();
    void cmi$stopAllEngines();
    void cmi$updateAllEnginesPower(int power);
}
