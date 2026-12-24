package local.cmi.missiles;

import net.minecraft.nbt.CompoundTag;

public final class RadarSpearModeRegression {
    public static void main(String[] args) throws Exception {
        CompoundTag nativeMissile = new CompoundTag();
        require(!RadarSpearMode.managed(nativeMissile));
        nativeMissile.putUUID("cmiOwner", java.util.UUID.randomUUID());
        require(!RadarSpearMode.managed(nativeMissile.copy()));
        require(RadarSpearMode.launchMode(nativeMissile) == RadarSpearMode.LaunchMode.NATIVE);
        CompoundTag launcher = new CompoundTag();
        launcher.putBoolean("cmiManaged", true);
        require(RadarSpearMode.launchMode(launcher) == RadarSpearMode.LaunchMode.REQUESTED);
        var shipTarget=new local.cmi.core.TargetId(local.cmi.core.TargetId.Kind.SABLE,java.util.UUID.randomUUID());
        var livingTarget=new local.cmi.core.TargetId(local.cmi.core.TargetId.Kind.ENTITY,java.util.UUID.randomUUID());
        require("direct_sable".equals(RadarSpearMode.launchProfile(launcher,shipTarget,false)));
        require("direct_living_base".equals(RadarSpearMode.launchProfile(launcher,livingTarget,false)));
        require("interceptor".equals(RadarSpearMode.launchProfile(launcher,livingTarget,true)));
        launcher.putString("cmiRadarProfile","explosive_sable");
        require("explosive_sable".equals(RadarSpearMode.launchProfile(launcher,shipTarget,false)));
        require(RadarSpearMode.launchProfile(launcher,livingTarget,false)==null);
        require(RadarSpearMode.launchProfile(launcher,shipTarget,true)==null);
        launcher.putString("cmiRadarProfile","direct_sable");
        require("direct_sable".equals(RadarSpearMode.launchProfile(launcher,shipTarget,false)));
        launcher.putInt("cmiRadarProfile",1);
        require(RadarSpearMode.launchProfile(launcher,shipTarget,false)==null);
        require(!RadarSpearMode.hasDesignation(launcher));
        launcher.putDouble("TargetX", 1); launcher.putDouble("TargetY", 2); launcher.putDouble("TargetZ", 3);
        require(RadarSpearMode.hasDesignation(launcher.copy()));
        launcher.putDouble("TargetZ", Double.NaN);
        require(!RadarSpearMode.hasDesignation(launcher));
        launcher.putString("cmiManaged", "malformed");
        require(RadarSpearMode.launchMode(launcher) == RadarSpearMode.LaunchMode.INVALID);
        java.util.UUID configuredOwner = java.util.UUID.fromString("f8cc0fb1-ecb5-4488-8a80-661a5d8b96d4");
        launcher.putUUID("cmiOwner", configuredOwner);
        require(RadarSpearMode.configurationOwnerMatches(launcher, configuredOwner));
        require(!RadarSpearMode.configurationOwnerMatches(launcher, java.util.UUID.randomUUID()));
        require(!RadarSpearMode.configurationOwnerMatches(new CompoundTag(), configuredOwner));
        require(RadarSpearMode.managedLaunchSourceAllowed(local.cmi.core.MountedBlockReference.Space.WORLD));
        require(!RadarSpearMode.managedLaunchSourceAllowed(local.cmi.core.MountedBlockReference.Space.SABLE));
        require(RadarSpearMode.managedLaunchFrameAllowed(local.cmi.core.MountedBlockReference.Space.SABLE, true));
        require(!RadarSpearMode.managedLaunchFrameAllowed(local.cmi.core.MountedBlockReference.Space.SABLE, false));
        require(!RadarSpearMode.managedLaunchSourceAllowed(null));
        CompoundTag managed = new CompoundTag();
        managed.putBoolean("cmiManaged", true);
        var target = java.util.UUID.randomUUID();
        managed.putUUID("cmiTargetId", target);
        managed.putString("cmiTargetKind", "ENTITY");
        require(RadarSpearMode.managed(managed.copy()) && managed.copy().getUUID("cmiTargetId").equals(target));
        managed.putString("cmiManaged", "invalid");
        require(RadarSpearMode.managed(managed));
        managed.putBoolean("cmiManaged", false);
        require(!RadarSpearMode.managed(managed));
        managed.putString("cmiRadarImpact", "broken");
        require(RadarSpearMode.managed(managed));
        managed.remove("cmiManaged");
        require(RadarSpearMode.managed(managed));
        String bridge = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/local/cmi/missiles/RadarSpearBridge.java"));
        require(bridge.contains("if (target.isEmpty() || !authorized(level, actor, target.get())) {"));
        require(bridge.contains("target.projectile()?CombatServices.canNeutralize(level,actor,target):CombatServices.canEngage(level,actor,target)"));
        require(bridge.contains("target_not_engageable"));
        require(bridge.contains("filter(c -> c.bounds().contains(point))"));
        require(bridge.contains("RadarSpearMode.managed(t) && !validManaged(level, missile)"));
        require(bridge.indexOf("RadarSpearImpact.arm(t, actor") < bridge.indexOf("t.putBoolean(\"cmiManaged\", true)"));
        require(bridge.contains("RadarSpearMode.launchProfile(source, target.get().id(), target.get().projectile())"));
        require(bridge.contains("MountedBlockReference.currentForLoadedComponent(level, launcher)"));
        require(bridge.contains("reference.actor(level)"));
        require(bridge.contains("RadarSpearMode.configurationOwnerMatches(source, actor.owner())"));
        require(bridge.contains("level.getBlockEntity(pos) != launcher"));
        require(bridge.contains("mounted_native_spawn_frame_unverified") && bridge.contains("managedLaunchFrameAllowed(reference.space(), false)"));
        require(bridge.contains("weapon != BlockWeaponRecoil.Weapon.MISSILE"));
        require(bridge.contains("!CombatServices.recordLaunchAttribution(t,level,actor)"));
        require(bridge.contains("CombatServices.clearLaunchAttribution(t);") && !bridge.contains("CombatServices.markLaunchAttribution("));
        require(bridge.contains("RadarSpearAreaDamage.impact(level, missile, hit, from, to)"));
        String hook = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/local/cmi/mixin/missiles/RadarSpearLaunchMixin.java"));
        require(hook.contains("ordinal = 3") && hook.contains("captureLaunch(server, projectile, pos, weapon)"));
        String entityHook = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/local/cmi/mixin/missiles/RadarSpearEntityMixin.java"));
        require(entityHook.contains("RadarSpearBridge.preflight(server, self)"));
        String automation = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/local/cmi/missiles/RadarSpearAutomation.java"));
        require(automation.contains("mountedOrUnknown(level, pos)"));
        require(!bridge.contains("b.putDouble(\"TargetX\""));
        System.out.println("Radar Spear mode regression checks passed");
    }
    private static void require(boolean value) {
        if (!value) throw new AssertionError("Radar Spear mode regression");
    }
}
