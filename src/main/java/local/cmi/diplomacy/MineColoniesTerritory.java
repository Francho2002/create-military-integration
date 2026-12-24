package local.cmi.diplomacy;

import java.util.function.BooleanSupplier;
import local.cmi.core.MountedBlockReference;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

/** Independent, read-only colony protection. Unknown locations are never treated as free land. */
public final class MineColoniesTerritory {
    public enum Status { NOT_INSTALLED, UNCLAIMED, CLAIMED, UNKNOWN }

    private MineColoniesTerritory() {}

    public static boolean blocks(Status status) {
        return status != Status.NOT_INSTALLED && status != Status.UNCLAIMED;
    }

    /** Runs the native lookup only after the caller has established a loaded physical position. */
    static Status classify(boolean physicalAndLoaded, boolean installed, BooleanSupplier nativeClaim) {
        if (!physicalAndLoaded) return Status.UNKNOWN;
        if (!installed) return Status.NOT_INSTALLED;
        if (nativeClaim == null) return Status.UNKNOWN;
        try {
            return nativeClaim.getAsBoolean() ? Status.CLAIMED : Status.UNCLAIMED;
        } catch (RuntimeException | LinkageError unavailable) {
            return Status.UNKNOWN;
        }
    }

    /** Queries the native colony index only for an already-loaded, physical world position. */
    public static Status resolve(ServerLevel level, BlockPos position) {
        // The native coordinate query calls getChunkAt; never invoke it for an unloaded chunk or plot.
        if (!MountedBlockReference.isPhysicalWorldPosition(level, position)) return Status.UNKNOWN;
        try {
            return classify(true, ModList.get().isLoaded("minecolonies"), () ->
                    com.minecolonies.api.colony.IColonyManager.getInstance().isCoordinateInAnyColony(level, position));
        } catch (RuntimeException | LinkageError unavailable) {
            return Status.UNKNOWN;
        }
    }
}
