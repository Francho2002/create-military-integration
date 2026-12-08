package local.cmi.core;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** Pure state gates shared by contextual controls and their deterministic regressions. */
public final class NativeControlsPolicy {
    public enum RadarSpearMode { NATIVE, DIRECT_SABLE, EXPLOSIVE_SABLE, INVALID, LOCKED }

    private NativeControlsPolicy() {}

    public static boolean validCiwsSetting(int row, int value) { return row == 0 && (value == 0 || value == 1); }

    public static boolean allowLegacyInterceptorCommand(boolean infraredSeeker, boolean cannonMount, boolean compactMount) {
        return !infraredSeeker && (cannonMount || compactMount);
    }

    public static RadarSpearMode nextRadarSpearMode(CompoundTag data) {
        if (data == null) return RadarSpearMode.INVALID;
        if (data.contains("cmiRadarAuto") && (!data.contains("cmiRadarAuto", Tag.TAG_BYTE) || data.getBoolean("cmiRadarAuto")))
            return RadarSpearMode.LOCKED;
        if (!data.contains("cmiManaged")) return RadarSpearMode.DIRECT_SABLE;
        if (!data.contains("cmiManaged", Tag.TAG_BYTE)) return RadarSpearMode.INVALID;
        if (!data.getBoolean("cmiManaged")) return RadarSpearMode.DIRECT_SABLE;
        if (!data.contains("cmiRadarProfile", Tag.TAG_STRING)) return RadarSpearMode.INVALID;
        return switch (data.getString("cmiRadarProfile")) {
            case "direct_sable" -> RadarSpearMode.EXPLOSIVE_SABLE;
            case "explosive_sable" -> RadarSpearMode.NATIVE;
            default -> RadarSpearMode.INVALID;
        };
    }

    public static boolean pendingLinkMatches(UUID player, UUID expectedPlayer, ResourceLocation dimension,
                                             ResourceLocation expectedDimension, BlockPos selected,
                                             BlockPos expectedSelected, long now, long expiresAt) {
        return player != null && expectedPlayer != null && player.equals(expectedPlayer) &&
                dimension != null && dimension.equals(expectedDimension) && selected != null && selected.equals(expectedSelected) &&
                now <= expiresAt;
    }
}
