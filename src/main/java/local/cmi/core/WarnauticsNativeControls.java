package local.cmi.core;

import java.util.ArrayDeque;
import java.util.Deque;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server-side policy adapters for the optional, exact Warnautics 1.2.1 contract. */
public final class WarnauticsNativeControls {
    private static final String LAUNCHPAD = "cbc_more_content:missile_launchpad";
    private static final String NETWORK_CONTROLLER = "create_radar:network_filterer";
    private static final String RADAR_MODE = "RADAR";
    private static final String COORDINATE_MODE = "COORDINATES";
    private static final double CONFIG_REACH_SQR = 64.0;
    // RocketPodBlock adds at most 0.006 per axis to its native muzzle point.
    private static final double ROCKET_POD_NATIVE_JITTER = 0.006000001;
    private record MountedLaunch(ServerLevel level, MountedBlockReference reference, Actor actor,
                                 BlockEntity component) {}
    private record RocketPodLaunchScope(MountedLaunch launch) {}
    private static final ThreadLocal<Deque<RocketPodLaunchScope>> ROCKET_POD_LAUNCHES =
            ThreadLocal.withInitial(ArrayDeque::new);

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
        MountedLaunch launch = currentMountedLaunch(level, launchpadPosition, LAUNCHPAD);
        if (launch == null) return false;
        try {
            boolean mounted = launch.reference().space() == MountedBlockReference.Space.SABLE;
            Object launchpad = launch.component();
            String mode = enumName(invokeComponentMethod(launchpad, "mode"));
            boolean currentOwner = CombatServices.identityConfirmed(level, launch.actor());
            if (RADAR_MODE.equals(mode)) {
                boolean targetAuthorized = allowRadarTarget(level, launch.actor(),
                        asBlockPos(invokeComponentMethod(launchpad, "radarLink")));
                boolean currentFrame = !mounted || missileLaunchFrameCurrent(level, launchpadPosition);
                return WarnauticsNativeControlsPolicy.mountedCruiseLaunchAllowed(mounted, true,
                        currentOwner, targetAuthorized, currentFrame);
            }
            if (!COORDINATE_MODE.equals(mode)) return false;
            // Stored plot coordinates do not establish the physical identity of a coordinate-mode target.
            if (mounted) return false;
            BlockPos target = asBlockPos(invokeComponentMethod(launchpad, "target"));
            if (!validPhysicalPosition(level, target) || CombatServices.sableSubLevelAt(level, target) != null) return false;
            return !CombatServices.isProtected(level, launch.actor(), Vec3.atCenterOf(target));
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    /** Gates aircraft Rocket Pods on Sable by their current platform owner, while retaining Warnautics' native fire path. */
    public static boolean withRocketPodLaunch(ServerLevel level, BlockPos position, BlockState state,
                                               BooleanSupplier nativeLaunch) {
        if (nativeLaunch == null) return false;
        if (level == null || position == null || state == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !level.hasChunkAt(position)) return false;
        Direction facing = stateFacing(state);
        if (facing == null) return false;
        BlockPos launchLookupPosition = position.relative(facing);
        BlockEntity component = level.getBlockEntity(position);
        if (component == null || component.isRemoved() || component.getLevel() != level ||
                !position.equals(component.getBlockPos()) || !state.equals(component.getBlockState())) return false;
        MountedBlockReference currentReference = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
        if (currentReference == null) return false;
        UUID subLevel;
        try {
            subLevel = CombatServices.sableSubLevelAt(level, launchLookupPosition);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
        if (currentReference.space() == MountedBlockReference.Space.WORLD && subLevel == null) {
            return nativeLaunch.getAsBoolean();
        }
        MountedLaunch launch = currentMountedLaunch(level, position, "cbc_more_content:rocket_pod");
        boolean currentComponent = subLevel != null && launch != null &&
                launch.reference().space() == MountedBlockReference.Space.SABLE &&
                subLevel.equals(launch.reference().shipUuid()) && subLevel.equals(currentReference.shipUuid()) &&
                currentReference.equals(launch.reference());
        boolean currentOwner = launch != null && CombatServices.identityConfirmed(level, launch.actor());
        boolean currentFrame = currentComponent && rocketPodFrameCurrent(level, position, facing);
        if (!WarnauticsNativeControlsPolicy.mountedRocketPodLaunchAllowed(currentComponent, currentOwner, currentFrame))
            return false;
        Deque<RocketPodLaunchScope> scopes = ROCKET_POD_LAUNCHES.get();
        scopes.push(new RocketPodLaunchScope(launch));
        try {
            return nativeLaunch.getAsBoolean();
        } finally {
            scopes.pop();
            if (scopes.isEmpty()) ROCKET_POD_LAUNCHES.remove();
        }
    }

    /** Records an immutable historical author only for the exact projectile added by an authorized mounted Rocket Pod. */
    public static void recordMountedRocketPodProjectile(ServerLevel level, Entity projectile) {
        if (level == null || projectile == null || projectile.level() != level || level.getServer() == null ||
                !level.getServer().isSameThread() ||
                !"cbc_more_content:hydra_70".equals(entityId(projectile))) return;
        Deque<RocketPodLaunchScope> scopes = ROCKET_POD_LAUNCHES.get();
        if (scopes.isEmpty()) {
            ROCKET_POD_LAUNCHES.remove();
            return;
        }
        RocketPodLaunchScope scope = scopes.peek();
        MountedLaunch launch = scope == null ? null : scope.launch();
        if (launch == null || launch.level() != level) return;
        try {
            MountedBlockReference current = MountedBlockReference.currentForLoadedComponent(level, launch.component()).orElse(null);
            Actor currentActor = current == null ? null : current.actor(level);
            if (current == null || !current.equals(launch.reference()) || currentActor == null ||
                    !launch.actor().owner().equals(currentActor.owner()) ||
                    !CombatServices.identityConfirmed(level, currentActor)) return;
            CombatServices.recordLaunchAttribution(projectile.getPersistentData(), level, currentActor);
        } catch (RuntimeException | LinkageError unavailable) {
            // The projectile remains unattributed; existing CMI effect protections then apply conservatively.
        }
    }

    private static MountedLaunch currentMountedLaunch(ServerLevel level, BlockPos position, String componentId) {
        if (level == null || position == null || componentId == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !level.hasChunkAt(position)) return null;
        try {
            BlockEntity component = level.getBlockEntity(position);
            if (component == null || component.isRemoved() || component.getLevel() != level ||
                    !position.equals(component.getBlockPos()) || !componentId.equals(blockEntityId(component))) return null;
            MountedBlockReference reference = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
            if (reference == null) return null;
            Actor actor = reference.actor(level);
            return CombatServices.identityConfirmed(level, actor)
                    ? new MountedLaunch(level, reference, actor, component) : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static boolean missileLaunchFrameCurrent(ServerLevel level, BlockPos launchpadPosition) {
        Vec3 anchor = Vec3.atCenterOf(launchpadPosition).add(0.0, 1.5, 0.0);
        return nativeWarnauticsLaunchFrameMatches(level, launchpadPosition, launchpadPosition, anchor,
                new Vec3(0.0, 1.0, 0.0), 1.0e-10);
    }

    private static boolean rocketPodFrameCurrent(ServerLevel level, BlockPos position, Direction facing) {
        Vec3 direction = new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Vec3 anchor = Vec3.atCenterOf(position).add(direction.scale(1.75));
        return nativeWarnauticsLaunchFrameMatches(level, position, position.relative(facing), anchor, direction,
                ROCKET_POD_NATIVE_JITTER);
    }

    /** Calls Warnautics' exact SableDropCompat contract and checks it against Sable's shared pose transform. */
    private static boolean nativeWarnauticsLaunchFrameMatches(ServerLevel level, BlockPos componentPosition,
                                                               BlockPos subLevelLookupPosition, Vec3 storedAnchor,
                                                               Vec3 storedDirection, double positionTolerance) {
        if (level == null || componentPosition == null || subLevelLookupPosition == null ||
                !finite(storedAnchor) || !finite(storedDirection) ||
                !Double.isFinite(positionTolerance) || positionTolerance < 0.0 ||
                level.getServer() == null || !level.getServer().isSameThread() ||
                !level.hasChunkAt(componentPosition) || !level.hasChunkAt(subLevelLookupPosition)) return false;
        try {
            var reference = MountedBlockReference.currentForLoadedComponent(level, level.getBlockEntity(componentPosition))
                    .orElse(null);
            if (reference == null || reference.space() != MountedBlockReference.Space.SABLE) return false;
            var resolved = reference.resolve(level).orElse(null);
            if (resolved == null || resolved.shipUuid() == null) return false;
            var container = dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer.getContainer(level);
            if (container == null || !(container.getSubLevel(resolved.shipUuid())
                    instanceof dev.ryanhcode.sable.sublevel.ServerSubLevel ship) || ship.isRemoved() ||
                    ship.getLevel() != level || ship.logicalPose() == null ||
                    !resolved.shipUuid().equals(ship.getUniqueId())) return false;
            Vec3 expectedPosition = MountedBlockReference.worldPointFromStoredPlotPosition(ship.logicalPose(), storedAnchor);
            Vec3 expectedDirection = MountedBlockReference.worldDirectionFromStoredPlotDirection(ship.logicalPose(), storedDirection);
            if (expectedPosition == null || expectedDirection == null) return false;

            ClassLoader loader = WarnauticsNativeControls.class.getClassLoader();
            Class<?> compat = Class.forName("com.cbc_more_content.compat.SableDropCompat", false, loader);
            Class<?> frameType = Class.forName("com.cbc_more_content.compat.SableDropCompat$LaunchFrame", false, loader);
            Object frame = compat.getMethod("resolveLaunch", ServerLevel.class, BlockPos.class, Vec3.class,
                    Vec3.class, Vec3.class).invoke(null, level, subLevelLookupPosition, storedAnchor, Vec3.ZERO, storedDirection);
            if (frame == null || !frameType.isInstance(frame) || frameType.getMethod("level").invoke(frame) != level)
                return false;
            Object framePosition = frameType.getMethod("pos").invoke(frame);
            Object frameVelocity = frameType.getMethod("vel").invoke(frame);
            Object frameDirection = frameType.getMethod("orientation").invoke(frame);
            if (!(framePosition instanceof Vec3 position) || !(frameVelocity instanceof Vec3 velocity) ||
                    !(frameDirection instanceof Vec3 direction) || !finite(position) || !finite(velocity) ||
                    !finite(direction) || !WarnauticsNativeControlsPolicy.launchFramePositionMatches(
                    position, expectedPosition, positionTolerance) ||
                    direction.distanceToSqr(expectedDirection) > 1.0e-10) return false;
            BlockPos physicalBlock = BlockPos.containing(position);
            return validPhysicalPosition(level, physicalBlock);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static Direction stateFacing(BlockState state) {
        if (state == null) return null;
        for (var entry : state.getValues().entrySet())
            if ("facing".equals(entry.getKey().getName()) && entry.getValue() instanceof Direction facing) return facing;
        return null;
    }

    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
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
