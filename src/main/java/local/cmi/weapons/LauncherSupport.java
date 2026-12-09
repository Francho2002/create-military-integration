package local.cmi.weapons;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import local.cmi.missiles.GuidanceMode;
import local.cmi.mixin.weapons.LauncherMaterialAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import rbasamoyai.createbigcannons.cannon_control.contraption.PitchOrientedContraptionEntity;
import rbasamoyai.createbigcannons.munitions.big_cannon.ProjectileBlock;
import rbasamoyai.createbigcannons.munitions.big_cannon.propellant.BigCannonPropellantBlock;
import riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedMunitionsLauncherContraption;
import riftyboi.cbcmodernwarfare.cannons.munitions_contraption_launcher.IMunitionsLauncherBlockEntity;
import riftyboi.cbcmodernwarfare.cannons.munitions_contraption_launcher.MunitionsLauncherBehavior;
import riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.MunitionsLauncherGuidanceBlock;
import riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.infrared_homing.InfraredSeekerGuidanceBlock;
import riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.propulsion.MunitionsLauncherThrusterBlock;

/** Powered launcher metadata from loaded blocks and its native material. */
public final class LauncherSupport {
    private LauncherSupport() {}
    public record Profile(float initialSpeed, double spawnDistance, InfraredSeekerGuidanceBlock seeker,
                          MunitionsLauncherBehavior guidanceBore, StructureBlockInfo guidanceInfo,
                          GuidanceMode.Configuration mode) {}
    public static boolean isLauncher(PitchOrientedContraptionEntity entity) {
        return entity != null && entity.getContraption() instanceof MountedMunitionsLauncherContraption;
    }

    /**
     * Read only the actual seeker installed in the live launcher contraption. Invalid settings retain
     * CMI's controller slot but do not produce an action; mount-side historical booleans are ignored.
     */
    public static GuidanceMode.Configuration configurationMode(PitchOrientedContraptionEntity entity) {
        if (!isLauncher(entity))
            return GuidanceMode.Configuration.NATIVE;
        var cannon = (MountedMunitionsLauncherContraption)entity.getContraption();
        List<GuidanceMode.Configuration> modes = new ArrayList<>();
        for (var blockEntity : cannon.presentBlockEntities.values()) {
            if (!(blockEntity instanceof IMunitionsLauncherBlockEntity bore)) continue;
            var info = ((MunitionsLauncherBehavior)bore.cannonBehavior()).block();
            if (!(info.state().getBlock() instanceof MunitionsLauncherGuidanceBlock)) continue;
            modes.add(configurationForGuidanceInfo(info));
        }
        return resolveConfiguration(modes);
    }

    /** Shared production contract used by both live mode resolution and managed-loadout inspection. */
    static GuidanceMode.Configuration configurationForGuidanceInfo(StructureBlockInfo info) {
        if (info == null || info.state() == null) return GuidanceMode.Configuration.INVALID;
        return configurationForGuidanceData(info.nbt(), info.state().getBlock().getClass());
    }

    /** Decode only NeoForge's nested persistent-data compound; unmanaged native guidance stays native. */
    static GuidanceMode.Configuration configurationForGuidanceData(CompoundTag serializedBlockEntity,
                                                                     Class<?> guidanceBlockClass) {
        if (guidanceBlockClass == null ||
                !MunitionsLauncherGuidanceBlock.class.isAssignableFrom(guidanceBlockClass))
            return GuidanceMode.Configuration.INVALID;
        GuidanceMode.Configuration mode = GuidanceMode.fromSerializedBlockEntity(serializedBlockEntity);
        boolean cmiSupportedSeeker = InfraredSeekerGuidanceBlock.class.isAssignableFrom(guidanceBlockClass);
        if (!cmiSupportedSeeker && mode.isManaged()) return GuidanceMode.Configuration.INVALID;
        return mode;
    }

    /** Resolve a single explicit seeker only; duplicate managed seekers and invalid tags fail closed. */
    static GuidanceMode.Configuration resolveConfiguration(List<GuidanceMode.Configuration> modes) {
        if (modes == null) return GuidanceMode.Configuration.INVALID;
        GuidanceMode.Configuration selected = GuidanceMode.Configuration.NATIVE;
        boolean managedIntent = false;
        for (GuidanceMode.Configuration mode : modes) {
            if (mode == null || mode == GuidanceMode.Configuration.INVALID) return GuidanceMode.Configuration.INVALID;
            if (!mode.isManaged()) continue;
            if (managedIntent || modes.size() != 1) return GuidanceMode.Configuration.INVALID;
            selected = mode;
            managedIntent = true;
        }
        return selected;
    }

    /** Whether this exact CBC mount has explicit CMI guidance configured on its loaded seeker. */
    public static boolean ownsController(net.minecraft.world.level.block.entity.BlockEntity mount) {
        PitchOrientedContraptionEntity entity = mount instanceof
                riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity compact
                ? WeaponAdapters.compactContraption(compact)
                : mount instanceof rbasamoyai.createbigcannons.cannon_control.cannon_mount.CannonMountBlockEntity standard
                        ? standard.getContraption() : null;
        return configurationMode(entity).ownsController();
    }
    /** Only a single IR seeker and an inert complete warhead are accepted. Native fireShot validates the full assembly. */
    public static Optional<Profile> inspect(ServerLevel level, PitchOrientedContraptionEntity entity) {
        if (!isLauncher(entity) || !(entity.getContraption() instanceof MountedMunitionsLauncherContraption cannon) ||
                cannon.getStartPos() == null) return Optional.empty();
        var material = ((LauncherMaterialAccess)cannon).cmi$material();
        if (material == null) return Optional.empty();
        var warhead = new ArrayList<StructureBlockInfo>();
        MunitionsLauncherBehavior guidanceBore = null;
        StructureBlockInfo guidanceInfo = null;
        InfraredSeekerGuidanceBlock seeker = null;
        boolean thruster = false, complete = false;
        BlockPos end = cannon.getStartPos().relative(cannon.initialOrientation().getOpposite());
        var breech = cannon.presentBlockEntities.get(end);
        if (breech instanceof riftyboi.cbcmodernwarfare.cannons.munitions_contraption_launcher.breeches.quickfiring.LauncherQuickFiringBreechBlockEntity quick && quick.getOpenProgress() > 0) return Optional.empty();
        BlockPos pos = breech instanceof riftyboi.cbcmodernwarfare.cannons.munitions_contraption_launcher.breeches.IBreechBlockEntity ? cannon.getStartPos() : end;
        int i;
        for (i = 0; i < 256 && cannon.presentBlockEntities.get(pos) instanceof IMunitionsLauncherBlockEntity bore; i++, pos = pos.relative(cannon.initialOrientation())) {
            var behavior = (MunitionsLauncherBehavior)bore.cannonBehavior();
            var info = behavior.block();
            var block = info.state().getBlock();
            if (block instanceof BigCannonPropellantBlock && !(block instanceof ProjectileBlock)) return Optional.empty();
            if (block instanceof MunitionsLauncherThrusterBlock) thruster = true;
            if (block instanceof MunitionsLauncherGuidanceBlock) {
                if (seeker != null || !(block instanceof InfraredSeekerGuidanceBlock ir)) return Optional.empty();
                seeker = ir; guidanceBore = behavior; guidanceInfo = info;
            }
            if (block instanceof ProjectileBlock projectile) {
                if (complete) return Optional.empty();
                warhead.add(info);
                if (projectile.isComplete(warhead, cannon.initialOrientation())) {
                    if (!WeaponAdapters.inert(projectile.getProjectile(level, warhead))) return Optional.empty();
                    complete = true;
                }
            }
        }
        if (i == 256 || !complete || !thruster || seeker == null) return Optional.empty();
        var dir = cannon.initialOrientation();
        double along = pos.getX()*dir.getStepX() + pos.getY()*dir.getStepY() + pos.getZ()*dir.getStepZ();
        return Optional.of(new Profile(material.properties().initialSpeed(), Math.max(0, along - 1), seeker,
                guidanceBore, guidanceInfo, configurationForGuidanceInfo(guidanceInfo)));
    }
}
