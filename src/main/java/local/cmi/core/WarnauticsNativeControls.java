package local.cmi.core;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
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
    private static final double NATIVE_FRAME_POSITION_EPSILON = 1.0e-6;
    private enum LaunchKind { ROCKET_POD, CRUISE_MISSILE, NATIVE_PASSTHROUGH }
    private record MountedLaunch(ServerLevel level, MountedBlockReference reference, Actor actor,
                                 BlockEntity component) {}
    private record MissileLaunchPlan(MountedLaunch launch, BlockPos position, BlockState state,
            boolean radarMode, BlockPos radarMonitorPosition, Entity radarTarget, BlockPos guidanceTarget) {}
    private static final class LaunchScope {
        final LaunchKind kind;
        final MountedLaunch launch;
        final BlockPos position;
        final BlockState state;
        final Direction rocketFacing;
        final boolean radarMode;
        final BlockPos radarMonitorPosition;
        final Entity radarTarget;
        final BlockPos guidanceTarget;
        Object nativeFrame;
        Vec3 nativeFramePosition;
        boolean frameCaptured;
        boolean guidanceTargetObserved;
        boolean targetEntityObserved;
        boolean spawnAttempted;
        boolean spawnConfirmed;

        LaunchScope(LaunchKind kind, MountedLaunch launch, BlockPos position, BlockState state,
                Direction rocketFacing, boolean radarMode, BlockPos radarMonitorPosition,
                Entity radarTarget, BlockPos guidanceTarget) {
            this.kind = kind;
            this.launch = launch;
            this.position = position.immutable();
            this.state = state;
            this.rocketFacing = rocketFacing;
            this.radarMode = radarMode;
            this.radarMonitorPosition = radarMonitorPosition == null ? null : radarMonitorPosition.immutable();
            this.radarTarget = radarTarget;
            this.guidanceTarget = guidanceTarget == null ? null : guidanceTarget.immutable();
        }
    }
    private static final ScopedContextStack<LaunchScope> NATIVE_LAUNCH_SCOPES = new ScopedContextStack<>();
    private static final RejectedWarnauticsLaunch REJECTED_LAUNCH = new RejectedWarnauticsLaunch();

    /** Internal one-use abort caught only by the matching outer native-launch wrapper. */
    private static final class RejectedWarnauticsLaunch extends RuntimeException {
        private RejectedWarnauticsLaunch() { super(null, null, false, false); }
    }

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

    /** True when the current launchpad and its effective native target pass the existing CMI policy. */
    public static boolean allowMissileLaunch(ServerLevel level, BlockPos launchpadPosition) {
        if (level == null || launchpadPosition == null || !level.hasChunkAt(launchpadPosition)) return false;
        return missileLaunchPlan(level, launchpadPosition, level.getBlockState(launchpadPosition)) != null;
    }

    /** Opens an exact, one-use launch scope around the original Cruise Missile method. */
    public static Object withCruiseMissileLaunch(ServerLevel level, BlockPos position, BlockState state,
            Supplier<Object> nativeLaunch) {
        if (nativeLaunch == null) return missileLaunchResult("NO_TARGET");
        MissileLaunchPlan plan = missileLaunchPlan(level, position, state);
        if (plan == null) return missileLaunchResult("NO_TARGET");
        LaunchScope scope = new LaunchScope(LaunchKind.CRUISE_MISSILE, plan.launch(), position, state, null,
                plan.radarMode(), plan.radarMonitorPosition(), plan.radarTarget(), plan.guidanceTarget());
        pushLaunchScope(scope);
        try {
            Object result;
            try {
                result = nativeLaunch.get();
            } catch (RejectedWarnauticsLaunch rejected) {
                return missileLaunchResult("NO_TARGET");
            }
            boolean nativeReportedSuccess = "LAUNCHED".equals(enumName(result));
            return WarnauticsNativeControlsPolicy.launchResultMatchesSpawn(nativeReportedSuccess,
                    scope.spawnConfirmed) ? result : missileLaunchResult("NO_TARGET");
        } finally {
            popLaunchScope(scope);
        }
    }

    /** Gates Sable-mounted Rocket Pods, then lets the exact native resolver provide the frame actually used. */
    public static boolean withRocketPodLaunch(ServerLevel level, BlockPos position, BlockState state,
            BooleanSupplier nativeLaunch) {
        if (nativeLaunch == null || level == null || position == null || state == null ||
                level.getServer() == null || !level.getServer().isSameThread() || !level.hasChunkAt(position)) return false;
        Direction facing = stateFacing(state);
        if (facing == null) return false;
        BlockEntity component = level.getBlockEntity(position);
        if (component == null || component.isRemoved() || component.getLevel() != level ||
                !position.equals(component.getBlockPos()) || !state.equals(component.getBlockState()) ||
                !"cbc_more_content:rocket_pod".equals(blockEntityId(component))) return false;
        MountedBlockReference reference = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
        if (reference == null) return false;
        BlockPos lookup = position.relative(facing);
        UUID subLevel;
        try {
            subLevel = CombatServices.sableSubLevelAt(level, lookup);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
        if (reference.space() == MountedBlockReference.Space.WORLD && subLevel == null) {
            // Mask any outer mounted launch scope while the native land path runs.
            // A resolver reached from this call must not borrow mounted authority.
            LaunchScope passThrough = new LaunchScope(LaunchKind.NATIVE_PASSTHROUGH, null, position, state,
                    null, false, null, null, null);
            pushLaunchScope(passThrough);
            try {
                return nativeLaunch.getAsBoolean();
            } finally {
                popLaunchScope(passThrough);
            }
        }
        MountedLaunch launch = currentMountedLaunch(level, position, "cbc_more_content:rocket_pod");
        boolean currentComponent = launch != null && subLevel != null &&
                reference.space() == MountedBlockReference.Space.SABLE &&
                reference.equals(launch.reference()) && subLevel.equals(launch.reference().shipUuid());
        boolean currentOwner = launch != null && CombatServices.identityConfirmed(level, launch.actor());
        if (!currentComponent || !currentOwner) return false;

        LaunchScope scope = new LaunchScope(LaunchKind.ROCKET_POD, launch, position, state, facing,
                false, null, null, null);
        pushLaunchScope(scope);
        try {
            boolean nativeReportedSuccess;
            try {
                nativeReportedSuccess = nativeLaunch.getAsBoolean();
            } catch (RejectedWarnauticsLaunch rejected) {
                return false;
            }
            return WarnauticsNativeControlsPolicy.launchResultMatchesSpawn(nativeReportedSuccess,
                    scope.spawnConfirmed) && nativeReportedSuccess;
        } finally {
            popLaunchScope(scope);
        }
    }

    /** Validates the actual resolveLaunch result returned to RocketPodBlock.launchRocket. */
    public static Object acceptNativeRocketPodLaunchFrame(ServerLevel level, BlockPos lookup, Vec3 anchor,
            Vec3 velocity, Vec3 direction, Object frame) {
        return acceptNativeLaunchFrame(LaunchKind.ROCKET_POD, level, lookup, anchor, velocity, direction, frame);
    }

    /** Validates the actual resolveLaunch result returned to MissileLaunchpadBlock.launch. */
    public static Object acceptNativeCruiseLaunchFrame(ServerLevel level, BlockPos lookup, Vec3 anchor,
            Vec3 velocity, Vec3 direction, Object frame) {
        return acceptNativeLaunchFrame(LaunchKind.CRUISE_MISSILE, level, lookup, anchor, velocity, direction, frame);
    }

    /** Verifies actual native resolver arguments and the returned Sable-transformed frame without resolving it twice. */
    private static Object acceptNativeLaunchFrame(LaunchKind kind, ServerLevel level, BlockPos lookup,
            Vec3 anchor, Vec3 velocity, Vec3 direction, Object frame) {
        LaunchScope scope = activeLaunchScope(level, kind);
        if (scope == null) return frame;
        if (scope.frameCaptured || !launchStillCurrent(scope) || frame == null) throw REJECTED_LAUNCH;
        Direction facing = kind == LaunchKind.ROCKET_POD ? scope.rocketFacing : Direction.UP;
        if (facing == null) throw REJECTED_LAUNCH;
        Vec3 nativeDirection = new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Vec3 expectedAnchor = kind == LaunchKind.ROCKET_POD
                ? Vec3.atCenterOf(scope.position).add(nativeDirection.scale(1.75))
                : Vec3.atCenterOf(scope.position).add(0.0, 1.5, 0.0);
        BlockPos expectedLookup = kind == LaunchKind.ROCKET_POD ? scope.position.relative(facing) : scope.position;
        double anchorTolerance = kind == LaunchKind.ROCKET_POD ? ROCKET_POD_NATIVE_JITTER : 1.0e-10;
        if (level != scope.launch.level() || !level.hasChunkAt(lookup) ||
                !WarnauticsNativeControlsPolicy.nativeLaunchArgumentsMatch(lookup, expectedLookup, anchor,
                        expectedAnchor, velocity, direction, nativeDirection, anchorTolerance)) throw REJECTED_LAUNCH;

        UUID resolvedSubLevel;
        try {
            resolvedSubLevel = CombatServices.sableSubLevelAt(level, lookup);
        } catch (RuntimeException | LinkageError unavailable) {
            throw REJECTED_LAUNCH;
        }
        Vec3 expectedPhysicalPosition = anchor;
        Vec3 expectedPhysicalDirection = direction.normalize();
        if (scope.launch.reference().space() == MountedBlockReference.Space.SABLE) {
            UUID expectedSubLevel = scope.launch.reference().shipUuid();
            if (expectedSubLevel == null || !expectedSubLevel.equals(resolvedSubLevel)) throw REJECTED_LAUNCH;
            MountedBlockReference.Resolved resolved = scope.launch.reference().resolve(level).orElse(null);
            if (resolved == null || !expectedSubLevel.equals(resolved.shipUuid())) throw REJECTED_LAUNCH;
            var container = dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer.getContainer(level);
            if (container == null || !(container.getSubLevel(expectedSubLevel)
                    instanceof dev.ryanhcode.sable.sublevel.ServerSubLevel ship) || ship.isRemoved() ||
                    ship.getLevel() != level || ship.logicalPose() == null ||
                    !expectedSubLevel.equals(ship.getUniqueId())) throw REJECTED_LAUNCH;
            expectedPhysicalPosition = MountedBlockReference.worldPointFromStoredPlotPosition(ship.logicalPose(), anchor);
            expectedPhysicalDirection = MountedBlockReference.worldDirectionFromStoredPlotDirection(
                    ship.logicalPose(), direction);
        } else if (resolvedSubLevel != null) {
            throw REJECTED_LAUNCH;
        }
        if (expectedPhysicalPosition == null || expectedPhysicalDirection == null) throw REJECTED_LAUNCH;
        try {
            ClassLoader loader = WarnauticsNativeControls.class.getClassLoader();
            Class<?> frameType = Class.forName("com.cbc_more_content.compat.SableDropCompat$LaunchFrame", false, loader);
            if (!frameType.isInstance(frame)) throw REJECTED_LAUNCH;
            Object frameLevel = frameType.getMethod("level").invoke(frame);
            Object framePosition = frameType.getMethod("pos").invoke(frame);
            Object frameVelocity = frameType.getMethod("vel").invoke(frame);
            Object frameDirection = frameType.getMethod("orientation").invoke(frame);
            if (frameLevel != level || !(framePosition instanceof Vec3 physicalPosition) ||
                    !(frameVelocity instanceof Vec3 physicalVelocity) ||
                    !(frameDirection instanceof Vec3 physicalDirection) || !finite(physicalVelocity) ||
                    !WarnauticsNativeControlsPolicy.nativeLaunchFrameMatches(physicalPosition, physicalDirection,
                            expectedPhysicalPosition, expectedPhysicalDirection, NATIVE_FRAME_POSITION_EPSILON) ||
                    !validPhysicalPosition(level, BlockPos.containing(physicalPosition))) throw REJECTED_LAUNCH;
            boolean currentOwner = CombatServices.identityConfirmed(level, scope.launch.actor());
            if (kind == LaunchKind.ROCKET_POD && !WarnauticsNativeControlsPolicy.mountedRocketPodLaunchAllowed(
                    true, currentOwner, true)) throw REJECTED_LAUNCH;
            if (kind == LaunchKind.CRUISE_MISSILE && scope.launch.reference().space() ==
                    MountedBlockReference.Space.SABLE &&
                    !WarnauticsNativeControlsPolicy.mountedCruiseLaunchAllowed(true, scope.radarMode,
                            currentOwner, scope.radarTarget != null, true)) throw REJECTED_LAUNCH;
            scope.nativeFrame = frame;
            scope.nativeFramePosition = physicalPosition;
            scope.frameCaptured = true;
            return frame;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            throw REJECTED_LAUNCH;
        }
    }

    /** Records the exact native guidance position and rejects coordinate fallback for radar launches. */
    public static void validateNativeCruiseGuidanceTarget(BlockPos target) {
        LaunchScope scope = activeCruiseLaunchScope();
        if (scope == null) return;
        if (!scope.frameCaptured || scope.guidanceTargetObserved || target == null ||
                !target.equals(scope.guidanceTarget) || !launchStillCurrent(scope) ||
                !cruiseTargetStillCurrent(scope)) throw REJECTED_LAUNCH;
        scope.guidanceTargetObserved = true;
    }

    /** Binds radar attribution to the exact live entity the native launch method installs on the projectile. */
    public static void validateNativeCruiseTargetEntity(Entity target) {
        LaunchScope scope = activeCruiseLaunchScope();
        if (scope == null) return;
        if (!scope.radarMode || scope.targetEntityObserved || target == null || target != scope.radarTarget ||
                !launchStillCurrent(scope) || !cruiseTargetStillCurrent(scope)) throw REJECTED_LAUNCH;
        scope.targetEntityObserved = true;
    }

    /** Runs before the native insertion, so a rejected or stale launch cannot consume its loaded missile. */
    public static void beforeNativeRocketPodSpawn(ServerLevel level, Entity projectile) {
        beforeNativeSpawn(LaunchKind.ROCKET_POD, level, projectile);
    }

    /** Runs before the native insertion, so a rejected or stale launch cannot consume its loaded missile. */
    public static void beforeNativeCruiseMissileSpawn(ServerLevel level, Entity projectile) {
        beforeNativeSpawn(LaunchKind.CRUISE_MISSILE, level, projectile);
    }

    private static void beforeNativeSpawn(LaunchKind kind, ServerLevel level, Entity projectile) {
        LaunchScope scope = activeLaunchScope(level, kind);
        if (scope == null) return;
        String expectedId = kind == LaunchKind.ROCKET_POD ? "cbc_more_content:hydra_70" :
                "cbc_more_content:cruise_missile";
        if (scope.spawnAttempted || !scope.frameCaptured || scope.nativeFrame == null ||
                !launchStillCurrent(scope) || projectile == null ||
                projectile.level() != level || !expectedId.equals(entityId(projectile)) ||
                !WarnauticsNativeControlsPolicy.launchFramePositionMatches(projectile.position(),
                        scope.nativeFramePosition, NATIVE_FRAME_POSITION_EPSILON) ||
                (kind == LaunchKind.CRUISE_MISSILE && (!scope.guidanceTargetObserved ||
                        (scope.radarMode && (!scope.targetEntityObserved || !cruiseTargetStillCurrent(scope))))))
            throw REJECTED_LAUNCH;
        scope.spawnAttempted = true;
    }

    /** Couples native insertion success to launch accounting and records the launcher, not its radar, as author. */
    public static boolean afterNativeRocketPodSpawn(ServerLevel level, Entity projectile, boolean accepted) {
        return afterNativeSpawn(LaunchKind.ROCKET_POD, level, projectile, accepted);
    }

    /** Couples native insertion success to launch accounting and records the launchpad, not its radar, as author. */
    public static boolean afterNativeCruiseMissileSpawn(ServerLevel level, Entity projectile, boolean accepted) {
        return afterNativeSpawn(LaunchKind.CRUISE_MISSILE, level, projectile, accepted);
    }

    private static boolean afterNativeSpawn(LaunchKind kind, ServerLevel level, Entity projectile, boolean accepted) {
        LaunchScope scope = activeLaunchScope(level, kind);
        if (scope == null) return accepted;
        if (!scope.spawnAttempted || scope.spawnConfirmed || !accepted) throw REJECTED_LAUNCH;
        scope.spawnConfirmed = true;
        try {
            MountedBlockReference current = MountedBlockReference.currentForLoadedComponent(level,
                    scope.launch.component()).orElse(null);
            Actor launcher = current == null ? null : current.actor(level);
            if (launchStillCurrent(scope) && current != null && current.equals(scope.launch.reference()) && launcher != null &&
                    scope.launch.actor().owner().equals(launcher.owner()) &&
                    CombatServices.identityConfirmed(level, launcher))
                CombatServices.recordLaunchAttribution(projectile.getPersistentData(), level, launcher);
        } catch (RuntimeException | LinkageError unavailable) {
            // The accepted projectile remains unattributed; existing effect checks then deny conservatively.
        }
        return true;
    }

    private static MissileLaunchPlan missileLaunchPlan(ServerLevel level, BlockPos position, BlockState state) {
        if (level == null || position == null || state == null || level.getServer() == null ||
                !level.getServer().isSameThread() || !level.hasChunkAt(position)) return null;
        MountedLaunch launch = currentMountedLaunch(level, position, LAUNCHPAD);
        if (launch == null || !state.equals(launch.component().getBlockState())) return null;
        try {
            boolean mounted = launch.reference().space() == MountedBlockReference.Space.SABLE;
            String mode = enumName(invokeComponentMethod(launch.component(), "mode"));
            if (RADAR_MODE.equals(mode)) {
                BlockPos monitor = asBlockPos(invokeComponentMethod(launch.component(), "radarLink"));
                Entity target = authorizedRadarTarget(level, launch.actor(), monitor);
                if (target == null) return null;
                return new MissileLaunchPlan(launch, position, state, true, monitor, target, target.blockPosition());
            }
            if (!COORDINATE_MODE.equals(mode) || mounted) return null;
            BlockPos target = asBlockPos(invokeComponentMethod(launch.component(), "target"));
            if (!validPhysicalPosition(level, target) || CombatServices.sableSubLevelAt(level, target) != null ||
                    CombatServices.isProtected(level, launch.actor(), Vec3.atCenterOf(target))) return null;
            return new MissileLaunchPlan(launch, position, state, false, null, null, target);
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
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

    private static void pushLaunchScope(LaunchScope scope) {
        NATIVE_LAUNCH_SCOPES.push(scope);
    }

    private static void popLaunchScope(LaunchScope scope) {
        NATIVE_LAUNCH_SCOPES.pop(scope);
    }

    private static LaunchScope activeLaunchScope(ServerLevel level, LaunchKind kind) {
        LaunchScope scope = NATIVE_LAUNCH_SCOPES.peek();
        if (scope == null || !WarnauticsNativeControlsPolicy.launchScopeMatches(scope.kind.name(), kind.name()))
            return null;
        return scope.launch != null && scope.launch.level() == level ? scope : null;
    }

    private static LaunchScope activeCruiseLaunchScope() {
        LaunchScope scope = NATIVE_LAUNCH_SCOPES.peek();
        return scope != null && WarnauticsNativeControlsPolicy.launchScopeMatches(
                scope.kind.name(), LaunchKind.CRUISE_MISSILE.name()) ? scope : null;
    }

    private static boolean launchStillCurrent(LaunchScope scope) {
        if (scope == null || scope.launch.level() == null || scope.launch.level().getServer() == null ||
                !scope.launch.level().getServer().isSameThread() || !scope.launch.level().hasChunkAt(scope.position))
            return false;
        ServerLevel level = scope.launch.level();
        BlockEntity component = scope.launch.component();
        if (component == null || component.isRemoved() || component.getLevel() != level ||
                !scope.position.equals(component.getBlockPos()) || !scope.state.equals(component.getBlockState()))
            return false;
        try {
            MountedBlockReference current = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
            Actor actor = current == null ? null : current.actor(level);
            return current != null && current.equals(scope.launch.reference()) && actor != null &&
                    scope.launch.actor().owner().equals(actor.owner()) && CombatServices.identityConfirmed(level, actor);
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static boolean cruiseTargetStillCurrent(LaunchScope scope) {
        if (scope == null || scope.kind != LaunchKind.CRUISE_MISSILE || !launchStillCurrent(scope)) return false;
        ServerLevel level = scope.launch.level();
        Object component = scope.launch.component();
        String mode = enumName(invokeComponentMethod(component, "mode"));
        if (scope.radarMode) {
            if (!RADAR_MODE.equals(mode) || !scope.radarMonitorPosition.equals(
                    asBlockPos(invokeComponentMethod(component, "radarLink")))) return false;
            Entity selected = authorizedRadarTarget(level, scope.launch.actor(), scope.radarMonitorPosition);
            return selected != null && selected == scope.radarTarget &&
                    selected.blockPosition().equals(scope.guidanceTarget);
        }
        if (!COORDINATE_MODE.equals(mode) ||
                !scope.guidanceTarget.equals(asBlockPos(invokeComponentMethod(component, "target")))) return false;
        try {
            return validPhysicalPosition(level, scope.guidanceTarget) &&
                    CombatServices.sableSubLevelAt(level, scope.guidanceTarget) == null &&
                    !CombatServices.isProtected(level, scope.launch.actor(), Vec3.atCenterOf(scope.guidanceTarget));
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static Object missileLaunchResult(String resultName) {
        try {
            Class<?> result = Class.forName("com.cbc_more_content.block.MissileLaunchpadBlock$Result", false,
                    WarnauticsNativeControls.class.getClassLoader());
            return result.getField(resultName).get(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            throw new IllegalStateException("Warnautics launch result contract is unavailable", unavailable);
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

    private static Entity authorizedRadarTarget(ServerLevel level, Actor launcher, BlockPos monitorPosition) {
        if (launcher == null || launcher.owner() == null || !validPhysicalPosition(level, monitorPosition)) return null;
        BlockPos controllerPosition = radarMonitorController(level, monitorPosition);
        if (!validPhysicalPosition(level, controllerPosition) ||
                !NETWORK_CONTROLLER.equals(blockEntityId(level.getBlockEntity(controllerPosition))) ||
                !NativeRadarNetworkBinding.singleRadarControllerCurrent(level, controllerPosition, launcher.owner()))
            return null;
        Actor radarOwner = CombatServices.actor(level, controllerPosition);
        if (!CombatServices.identityConfirmed(level, radarOwner) || !launcher.owner().equals(radarOwner.owner()))
            return null;

        String selected = radarSelectedContact(level, monitorPosition);
        UUID targetId;
        try { targetId = selected == null ? null : UUID.fromString(selected); }
        catch (IllegalArgumentException malformed) { return null; }
        if (targetId == null) return null;
        Entity target = level.getEntity(targetId);
        if (target == null || !target.isAlive() || target.isRemoved() || target.level() != level ||
                level.getEntity(targetId) != target || !validPhysicalPosition(level, target.blockPosition())) return null;
        if (CombatServices.sableSubLevelAt(level, target.blockPosition()) != null) return null;
        var contact = CombatServices.resolve(level, new TargetId(TargetId.Kind.ENTITY, targetId)).orElse(null);
        if (contact == null) return null;
        boolean projectile = CombatServices.projectile(target) ||
                WarnauticsNativeControlsPolicy.projectileId(entityId(target));
        boolean neutralization = projectile && CombatServices.canNeutralize(level, launcher, contact);
        boolean combat = !projectile && CombatServices.canEngage(level, launcher, contact);
        return WarnauticsNativeControlsPolicy.targetActionAllowed(true, true,
                target.level() == level, false, false, projectile, combat, neutralization) ? target : null;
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
