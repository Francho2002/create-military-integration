package local.cmi.core;

import java.lang.reflect.Method;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server-side policy adapters for the optional, exact Warnautics 1.2.1 contract. */
public final class WarnauticsNativeControls {
    private static final String LAUNCHPAD = "cbc_more_content:missile_launchpad";
    private static final String NETWORK_CONTROLLER = "create_radar:network_filterer";
    private static final String RADAR_MODE = "RADAR";
    private static final String COORDINATE_MODE = "COORDINATES";
    private static final double CONFIG_REACH_SQR = 64.0;

    private WarnauticsNativeControls() {}

    /** Revalidates the real server player and the current exact component immediately before a native write. */
    public static boolean authorizedPayload(IPayloadContext context, Object payload, String accessorName,
                                            String expectedComponentId) {
        if (context == null || payload == null || accessorName == null) return false;
        Player player = context.player();
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel level)) return false;
        BlockPos position = packetPosition(payload, accessorName);
        if (position == null) return false;
        return authorizedCurrentOwner(level, serverPlayer, position, expectedComponentId);
    }

    public static boolean authorizedRadarSettingsPayload(IPayloadContext context, Object payload) {
        if (context == null || payload == null) return false;
        Player player = context.player();
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel level)) return false;
        BlockPos position = packetPosition(payload, "controller");
        if (position == null || level.getServer() == null || !level.getServer().isSameThread() ||
                !level.hasChunkAt(position)) return false;
        try {
            String componentId = blockEntityId(level.getBlockEntity(position));
            return WarnauticsNativeControlsPolicy.radarSettingsComponentId(componentId) &&
                    authorizedCurrentOwner(level, serverPlayer, position, componentId);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** The native DropBombBlock has no BlockEntity identity; preserve its original settings-key path. */
    public static boolean authorizedConfigureBombPayload(IPayloadContext context, Object payload) {
        if (context == null || payload == null) return false;
        Player player = context.player();
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel level)) return false;
        BlockPos position = packetPosition(payload, "pos");
        if (position == null || level.getServer() == null || !level.getServer().isSameThread() ||
                player.level() != level || !level.hasChunkAt(position) ||
                player.distanceToSqr(Vec3.atCenterOf(position)) > CONFIG_REACH_SQR) return false;
        try {
            if (CombatServices.sableSubLevelAt(level, position) != null) return false;
            BlockEntity component = level.getBlockEntity(position);
            if (component != null)
                return !component.isRemoved() && authorizedCurrentOwner(level, serverPlayer, position,
                        "cbc_more_content:hardpoint");
            var blockKey = BuiltInRegistries.BLOCK.getKey(level.getBlockState(position).getBlock());
            return blockKey != null && WarnauticsNativeControlsPolicy.nativeDropBombBlockId(blockKey.toString());
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Preserve the native password-protected disarm route; setting/arming a C4 code requires its owner. */
    public static boolean authorizedC4CodePayload(IPayloadContext context, Object payload) {
        Boolean disarm = packetBoolean(payload, "disarm");
        if (Boolean.TRUE.equals(disarm)) return true;
        return Boolean.FALSE.equals(disarm) &&
                authorizedPayload(context, payload, "pos", "cbc_more_content:c4");
    }

    private static BlockPos packetPosition(Object payload, String accessorName) {
        try {
            Method method = payload.getClass().getMethod(accessorName);
            Object result = method.invoke(payload);
            return result instanceof BlockPos position ? position : null;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    private static Boolean packetBoolean(Object payload, String accessorName) {
        try {
            Method method = payload.getClass().getMethod(accessorName);
            Object result = method.invoke(payload);
            return result instanceof Boolean value ? value : null;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    private static boolean authorizedCurrentOwner(ServerLevel level, ServerPlayer player,
                                                   BlockPos position, String expectedComponentId) {
        if (level == null || player == null || position == null || expectedComponentId == null ||
                level.getServer() == null || !level.getServer().isSameThread() || player.level() != level ||
                !level.hasChunkAt(position))
            return false;
        try {
            BlockEntity component = level.getBlockEntity(position);
            if (component == null || component.isRemoved() || component.getLevel() != level ||
                    !component.getBlockPos().equals(position)) return false;
            var key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(component.getType());
            if (key == null || !expectedComponentId.equals(key.toString())) return false;
            MountedBlockReference reference = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
            if (reference == null) return false;
            NativeConfigurationService.Authorization authorization =
                    NativeConfigurationService.authorize(level, player, reference, component);
            return authorization.allowed() && authorization.owner() != null &&
                    player.getUUID().equals(authorization.owner().owner());
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Gate at the native launch entry so radar coordinate fallback cannot bypass target authorization. */
    public static boolean allowMissileLaunch(ServerLevel level, BlockPos launchpadPosition) {
        if (level == null || launchpadPosition == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !level.hasChunkAt(launchpadPosition)) return false;
        try {
            if (CombatServices.sableSubLevelAt(level, launchpadPosition) != null) return false;
            BlockEntity component = level.getBlockEntity(launchpadPosition);
            if (component == null || component.isRemoved() || component.getLevel() != level ||
                    !component.getBlockPos().equals(launchpadPosition) || !LAUNCHPAD.equals(blockEntityId(component)))
                return false;
            Actor launcher = CombatServices.actor(level, launchpadPosition);
            if (!CombatServices.identityConfirmed(level, launcher)) return false;

            Object launchpad = component;
            String mode = enumName(invokeComponentMethod(launchpad, "mode"));
            if (RADAR_MODE.equals(mode))
                return allowRadarTarget(level, launcher, asBlockPos(invokeComponentMethod(launchpad, "radarLink")));
            if (!COORDINATE_MODE.equals(mode)) return false;
            BlockPos target = asBlockPos(invokeComponentMethod(launchpad, "target"));
            if (!validPhysicalPosition(level, target) || CombatServices.sableSubLevelAt(level, target) != null) return false;
            return !CombatServices.isProtected(level, launcher, Vec3.atCenterOf(target));
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static boolean allowRadarTarget(ServerLevel level, Actor launcher, BlockPos monitorPosition) {
        if (!validPhysicalPosition(level, monitorPosition)) return false;
        BlockPos controllerPosition = radarMonitorController(level, monitorPosition);
        if (!validPhysicalPosition(level, controllerPosition) ||
                !NETWORK_CONTROLLER.equals(blockEntityId(level.getBlockEntity(controllerPosition))) ||
                !NativeRadarNetworkBinding.singleRadarControllerCurrent(level, controllerPosition, launcher.owner()))
            return false;
        Actor radarOwner = CombatServices.actor(level, controllerPosition);
        if (!CombatServices.identityConfirmed(level, radarOwner) || !launcher.owner().equals(radarOwner.owner()))
            return false;

        String selected = radarSelectedContact(level, monitorPosition);
        UUID targetId;
        try { targetId = selected == null ? null : UUID.fromString(selected); }
        catch (IllegalArgumentException malformed) { return false; }
        if (targetId == null) return false;
        Entity target = level.getEntity(targetId);
        if (target == null || !target.isAlive() || target.isRemoved() || target.level() != level ||
                level.getEntity(targetId) != target || !validPhysicalPosition(level, target.blockPosition())) return false;
        if (CombatServices.sableSubLevelAt(level, target.blockPosition()) != null) return false;
        var contact = CombatServices.resolve(level, new TargetId(TargetId.Kind.ENTITY, targetId)).orElse(null);
        if (contact == null) return false;
        boolean projectile = CombatServices.projectile(target) ||
                WarnauticsNativeControlsPolicy.projectileId(entityId(target));
        boolean neutralization = projectile && CombatServices.canNeutralize(level, launcher, contact);
        boolean combat = !projectile && CombatServices.canEngage(level, launcher, contact);
        return WarnauticsNativeControlsPolicy.targetActionAllowed(true, true,
                target.level() == level, false, false, projectile, combat, neutralization);
    }

    /** Captures launch history only from the exact native radar launch setter after launch authorization passed. */
    public static void recordRadarLaunchAttribution(ServerLevel level, BlockPos monitorPosition, Entity projectile) {
        if (level == null || monitorPosition == null || projectile == null || projectile.level() != level ||
                level.getServer() == null || !level.getServer().isSameThread() ||
                !WarnauticsNativeControlsPolicy.projectileId(entityId(projectile))) return;
        try {
            BlockPos controllerPosition = radarMonitorController(level, monitorPosition);
            if (!validPhysicalPosition(level, controllerPosition)) return;
            Actor actor = CombatServices.actor(level, controllerPosition);
            if (!CombatServices.identityConfirmed(level, actor) ||
                    !NativeRadarNetworkBinding.singleRadarControllerCurrent(level, controllerPosition, actor.owner())) return;
            CombatServices.recordLaunchAttribution(projectile.getPersistentData(), level, actor);
        } catch (RuntimeException | LinkageError ignored) {
            // Attribution remains absent; the existing unknown-source protections then apply.
        }
    }

    /** Aim-9 can only intercept targets already allowed by CMI's separate neutralization policy. */
    public static boolean allowAim9Target(ServerLevel level, BlockPos interceptorPosition, Entity target) {
        if (level == null || interceptorPosition == null || target == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !level.hasChunkAt(interceptorPosition) ||
                !level.hasChunkAt(target.blockPosition()) || target.level() != level || !target.isAlive() ||
                target.isRemoved() || level.getEntity(target.getUUID()) != target ||
                !"cbc_more_content:cruise_missile".equals(entityId(target))) return false;
        try {
            if (CombatServices.sableSubLevelAt(level, interceptorPosition) != null ||
                    CombatServices.sableSubLevelAt(level, target.blockPosition()) != null) return false;
            BlockEntity interceptor = level.getBlockEntity(interceptorPosition);
            if (interceptor == null || interceptor.isRemoved() || interceptor.getLevel() != level ||
                    !interceptor.getBlockPos().equals(interceptorPosition) ||
                    !"cbc_more_content:aim9".equals(blockEntityId(interceptor))) return false;
            Actor actor = CombatServices.actor(level, interceptorPosition);
            if (!CombatServices.identityConfirmed(level, actor)) return false;
            var contact = CombatServices.resolve(level,
                    new TargetId(TargetId.Kind.ENTITY, target.getUUID())).orElse(null);
            return contact != null && CombatServices.canNeutralize(level, actor, contact);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static boolean validPhysicalPosition(ServerLevel level, BlockPos position) {
        return position != null && position.getY() >= level.getMinBuildHeight() &&
                position.getY() < level.getMaxBuildHeight() && level.getWorldBorder().isWithinBounds(position) &&
                level.hasChunkAt(position);
    }

    private static String blockEntityId(BlockEntity component) {
        if (component == null) return null;
        var key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(component.getType());
        return key == null ? null : key.toString();
    }

    private static String entityId(Entity entity) {
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key == null ? null : key.toString();
    }

    private static BlockPos radarMonitorController(ServerLevel level, BlockPos monitorPosition) {
        Object value = invokeRadarCompat("monitorController", new Class<?>[]{net.minecraft.world.level.Level.class,
                BlockPos.class}, new Object[]{level, monitorPosition});
        return value instanceof BlockPos position ? position : null;
    }

    private static String radarSelectedContact(ServerLevel level, BlockPos monitorPosition) {
        Object value = invokeRadarCompat("selectedContact", new Class<?>[]{net.minecraft.world.level.Level.class,
                BlockPos.class}, new Object[]{level, monitorPosition});
        return value instanceof String selected ? selected : null;
    }

    private static Object invokeRadarCompat(String methodName, Class<?>[] signature, Object[] arguments) {
        try {
            Class<?> compat = Class.forName("com.cbc_more_content.compat.RadarCompat", false,
                    WarnauticsNativeControls.class.getClassLoader());
            return compat.getMethod(methodName, signature).invoke(null, arguments);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return null;
        }
    }

    private static String enumName(Object value) {
        return value instanceof Enum<?> enumeration ? enumeration.name() : null;
    }

    private static BlockPos asBlockPos(Object value) {
        return value instanceof BlockPos position ? position : null;
    }

    private static Object invokeComponentMethod(Object component, String methodName) {
        if (component == null || methodName == null) return null;
        try {
            return component.getClass().getMethod(methodName).invoke(component);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }
}
