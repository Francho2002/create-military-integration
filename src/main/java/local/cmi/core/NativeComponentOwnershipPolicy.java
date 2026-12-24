package local.cmi.core;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Exact component families for which authenticated placement may establish a land owner. */
public final class NativeComponentOwnershipPolicy {
    public enum Endpoint { RADAR, CONTROL_NODE, HARDPOINT, CONFIGURATION_ONLY, UNSUPPORTED }

    private NativeComponentOwnershipPolicy() {}

    public static boolean supportsPlacementCapture(BlockEntity component) {
        if (component == null) return false;
        if (supportsPlacementCapture(component.getClass())) return true;
        ResourceLocation key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(component.getType());
        return key != null && supportsPlacementCaptureId(key.toString());
    }

    static boolean supportsPlacementCapture(Class<?> type) {
        if (type == null) return false;
        return riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity.class.isAssignableFrom(type) ||
                rbasamoyai.createbigcannons.cannon_control.cannon_mount.CannonMountBlockEntity.class.isAssignableFrom(type) ||
                riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.infrared_homing.InfraredSeekerGuidanceBlockEntity.class.isAssignableFrom(type) ||
                com.happysg.radar.block.radar.plane.StationaryRadarBlockEntity.class.isAssignableFrom(type) ||
                com.happysg.radar.block.radar.bearing.RadarBearingBlockEntity.class.isAssignableFrom(type) ||
                com.happysg.radar.block.controller.networkcontroller.NetworkFiltererBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.EmptyMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.FireSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.SeekerSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.StrikeSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.RotaryAutoCannonBlockEntity.class.isAssignableFrom(type) ||
                dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity.class.isAssignableFrom(type) ||
                dev.lumareth.moremissiles.block.entity.HardpointBlockEntity.class.isAssignableFrom(type) ||
                dev.lumareth.moremissiles.block.entity.WingtipHardpointBlockEntity.class.isAssignableFrom(type);
    }

    /** Optional Air War support is keyed by the exact registry IDs, never by optional class linkage. */
    static boolean supportsPlacementCaptureId(String registryId) {
        return AirWarNativeControlsPolicy.placementCaptureType(registryId) ||
                WarnauticsNativeControlsPolicy.placementCaptureType(registryId);
    }

    public static Endpoint betterMissilesEndpoint(BlockEntity component) {
        return component == null ? Endpoint.UNSUPPORTED : betterMissilesEndpoint(component.getClass());
    }

    static Endpoint betterMissilesEndpoint(Class<?> type) {
        if (type == null) return Endpoint.UNSUPPORTED;
        if (dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity.class.isAssignableFrom(type))
            return Endpoint.CONTROL_NODE;
        if (com.happysg.radar.block.radar.plane.StationaryRadarBlockEntity.class.isAssignableFrom(type) ||
                com.happysg.radar.block.radar.bearing.RadarBearingBlockEntity.class.isAssignableFrom(type))
            return Endpoint.RADAR;
        if (isBetterMissilesHardpoint(type) ||
                com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.EmptyMissileHardpointBlockEntity.class.isAssignableFrom(type))
            return Endpoint.HARDPOINT;
        if (com.wariumce.block.entity.FireSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.SeekerSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.StrikeSpearMissileHardpointBlockEntity.class.isAssignableFrom(type) ||
                com.wariumce.block.entity.RotaryAutoCannonBlockEntity.class.isAssignableFrom(type))
            return Endpoint.CONFIGURATION_ONLY;
        return Endpoint.UNSUPPORTED;
    }

    private static boolean isBetterMissilesHardpoint(Class<?> type) {
        return dev.lumareth.moremissiles.block.entity.HardpointBlockEntity.class.isAssignableFrom(type) ||
                dev.lumareth.moremissiles.block.entity.WingtipHardpointBlockEntity.class.isAssignableFrom(type);
    }
}
