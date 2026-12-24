package local.cmi.core;

import com.simibubi.create.AllItems;
import com.simibubi.create.api.event.BlockEntityBehaviourEvent;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.Locale;
import local.cmi.missiles.GuidanceMode;
import local.cmi.missiles.RadarSpearAutomation;
import local.cmi.weapons.CiwsCoordinator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Contextual, server-authorized controls that reuse Create and the native block interactions. */
public final class NativeBlockControls {
    private static final String CIWS_MODE = "cmiCIWS";
    private static final BehaviourType<ScrollValueBehaviour> CIWS_BEHAVIOUR_TYPE = new BehaviourType<>("cmi_ciws_mode");

    private NativeBlockControls() {}

    public static void attachCreateBehaviours(BlockEntityBehaviourEvent event) {
        event.forType(riftyboi.cbcmodernwarfare.index.CBCModernWarfareBlockEntities.COMPACT_MOUNT.get(),
                mount -> {
                    // A private BehaviourType avoids replacing a Create/third-party scroll control.
                    event.remove(CIWS_BEHAVIOUR_TYPE);
                    event.attach(new CiwsModeBehaviour(mount));
                });
    }

    public static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!NativeControlsPolicy.canHandleBlockControl(event.isCanceled(),
                event.getUseBlock() == TriState.FALSE, event.getUseItem() == TriState.FALSE, event.getHand())) return;
        BlockEntity component = event.getLevel().getBlockEntity(event.getPos());
        Player player = event.getEntity();
        boolean guidanceSeeker = component instanceof riftyboi.cbcmodernwarfare.munitions.munitions_contraption_launcher.guidance.infrared_homing.InfraredSeekerGuidanceBlockEntity &&
                player.isCrouching() && event.getItemStack().isEmpty();
        boolean radarSpear = (component instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity ||
                component instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity) &&
                AllItems.WRENCH.isIn(event.getItemStack());
        if (!guidanceSeeker && !radarSpear) return;

        // The seeker has no native empty-hand action. Warium reload stays untouched because it uses an empty hand;
        // the wrench context is not an interaction implemented by either Radar Spear block.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel level) ||
                !(player instanceof ServerPlayer serverPlayer)) return;

        if (guidanceSeeker) cycleGuidanceMode(level, serverPlayer, event.getPos(), component);
        else if (player.isCrouching()) cycleRadarSpearMode(level, serverPlayer, event.getPos(), component);
        else toggleRadarSpearAuto(level, serverPlayer, event.getPos(), component);
    }

    private static void cycleGuidanceMode(ServerLevel level, ServerPlayer player, BlockPos pos, BlockEntity component) {
        var authorization = authorize(level, player, pos, component);
        if (!authorization.allowed()) {
            tell(player, "cmi.control.denial." + authorization.denial().name().toLowerCase(Locale.ROOT));
            return;
        }
        var current = GuidanceMode.fromPersistentData(component.getPersistentData());
        if (current == GuidanceMode.Configuration.INVALID) {
            tell(player, "cmi.control.invalid_state");
            return;
        }
        var next = current.next();
        if (!NativeConfigurationService.persistGuidanceMode(authorization, next)) {
            tell(player, "cmi.control.stale");
            return;
        }
        tell(player, switch (next) {
            case NATIVE -> "cmi.control.guidance.native";
            case MANAGED -> "cmi.control.guidance.managed";
            case INTERCEPTOR -> "cmi.control.guidance.interceptor";
            case INVALID -> "cmi.control.invalid_state";
        });
    }

    private static void cycleRadarSpearMode(ServerLevel level, ServerPlayer player, BlockPos pos, BlockEntity component) {
        var authorization = authorize(level, player, pos, component);
        if (!authorization.allowed()) {
            tell(player, "cmi.control.denial." + authorization.denial().name().toLowerCase(Locale.ROOT));
            return;
        }
        NativeControlsPolicy.RadarSpearMode next = NativeControlsPolicy.nextRadarSpearMode(component.getPersistentData());
        if (next == NativeControlsPolicy.RadarSpearMode.LOCKED) {
            tell(player, "cmi.control.spear.disable_auto_first");
            return;
        }
        if (next == NativeControlsPolicy.RadarSpearMode.INVALID) {
            tell(player, "cmi.control.invalid_state");
            return;
        }
        boolean saved = switch (next) {
            case NATIVE -> NativeConfigurationService.persistBoolean(authorization, "cmiManaged", false);
            case DIRECT_SABLE -> NativeConfigurationService.persistRadarSpearProfile(authorization, "direct_sable");
            case EXPLOSIVE_SABLE -> NativeConfigurationService.persistRadarSpearProfile(authorization, "explosive_sable");
            default -> false;
        };
        if (!saved) {
            tell(player, "cmi.control.stale");
            return;
        }
        tell(player, switch (next) {
            case NATIVE -> "cmi.control.spear.native";
            case DIRECT_SABLE -> "cmi.control.spear.direct";
            case EXPLOSIVE_SABLE -> "cmi.control.spear.explosive";
            default -> "cmi.control.invalid_state";
        });
    }

    private static void toggleRadarSpearAuto(ServerLevel level, ServerPlayer player, BlockPos pos, BlockEntity component) {
        var authorization = authorize(level, player, pos, component);
        if (!authorization.allowed()) {
            tell(player, "cmi.control.denial." + authorization.denial().name().toLowerCase(Locale.ROOT));
            return;
        }
        var data = component.getPersistentData();
        if (data.contains("cmiRadarAuto") && !data.contains("cmiRadarAuto", Tag.TAG_BYTE)) {
            tell(player, "cmi.control.invalid_state");
            return;
        }
        boolean enabled = !data.getBoolean("cmiRadarAuto");
        if (enabled) {
            if (!(component instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity)) {
                tell(player, "cmi.control.spear.load_before_auto");
                return;
            }
            String error = RadarSpearAutomation.enableError(level, pos, player.getUUID());
            if (error != null) {
                tell(player, "cmi.control.spear.auto_rejected");
                return;
            }
        }
        var fresh = authorize(level, player, pos, component);
        if (!fresh.allowed() || fresh.component() != component) {
            tell(player, "cmi.control.stale");
            return;
        }
        RadarSpearAutomation.setEnabled(component, enabled);
        sync(component);
        tell(player, enabled ? "cmi.control.spear.auto_on" : "cmi.control.spear.auto_off");
    }

    private static NativeConfigurationService.Authorization authorize(ServerLevel level, ServerPlayer player,
                                                                       BlockPos pos, BlockEntity component) {
        MountedBlockReference reference = MountedBlockReference.currentForLoadedComponent(level, component).orElse(null);
        if (reference == null || reference.space() == MountedBlockReference.Space.WORLD && !reference.position().equals(pos) ||
                reference.space() == MountedBlockReference.Space.SABLE &&
                        !(component instanceof riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity ||
                                component instanceof com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity ||
                                component instanceof com.wariumce.block.entity.EmptyMissileHardpointBlockEntity))
            return NativeConfigurationService.authorize(level, player, null, component);
        return NativeConfigurationService.authorize(level, player, reference, component);
    }

    private static void sync(BlockEntity component) {
        if (component == null || component.getLevel() == null) return;
        if (component instanceof com.simibubi.create.foundation.blockEntity.SyncedBlockEntity synced) {
            synced.sendData();
            return;
        }
        var level = component.getLevel();
        if (!level.isClientSide()) level.sendBlockUpdated(component.getBlockPos(), component.getBlockState(),
                component.getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    private static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
    }

    private static final class CiwsModeBehaviour extends ScrollValueBehaviour {
        private final riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity mount;

        private CiwsModeBehaviour(riftyboi.cbcmodernwarfare.cannon_control.compact_mount.CompactCannonMountBlockEntity mount) {
            super(Component.translatable("cmi.control.ciws.label"), mount, new CenteredSideValueBoxTransform());
            this.mount = mount;
            setLabel(Component.translatable("cmi.control.ciws.label"));
            between(0, 1).requiresWrench().withFormatter(value -> Component.translatable(
                    value == 1 ? "cmi.control.ciws.on" : "cmi.control.ciws.off").getString());
        }

        @Override public BehaviourType<?> getType() { return CIWS_BEHAVIOUR_TYPE; }

        @Override public void initialize() {
            super.initialize();
            refreshValue();
        }

        @Override public void setValueSettings(Player player, ValueSettings settings, boolean ctrlDown) {
            if (!(player instanceof ServerPlayer serverPlayer) || !(mount.getLevel() instanceof ServerLevel level)) return;
            if (settings == null || !NativeControlsPolicy.validCiwsSetting(settings.row(), settings.value())) {
                refreshValue();
                mount.sendData();
                tell(serverPlayer, "cmi.control.invalid_value");
                return;
            }
            boolean enabled = settings.value() == 1;
            var authorization = authorize(level, serverPlayer, mount.getBlockPos(), mount);
            if (!authorization.allowed()) {
                refreshValue();
                mount.sendData();
                tell(serverPlayer, "cmi.control.denial." + authorization.denial().name().toLowerCase(Locale.ROOT));
                return;
            }
            if (enabled) {
                String error = CiwsCoordinator.enableError(level, mount.getBlockPos(), serverPlayer.getUUID());
                if (error != null) {
                    refreshValue();
                    mount.sendData();
                    tell(serverPlayer, "cmi.control.ciws.enable_rejected");
                    return;
                }
            }
            var fresh = authorize(level, serverPlayer, mount.getBlockPos(), mount);
            if (!fresh.allowed() || fresh.component() != mount) {
                refreshValue();
                mount.sendData();
                tell(serverPlayer, "cmi.control.stale");
                return;
            }
            if (authorization.reference().space() == MountedBlockReference.Space.SABLE) {
                if (enabled) {
                    refreshValue();
                    mount.sendData();
                    tell(serverPlayer, "cmi.control.ciws.enable_rejected");
                    return;
                }
                CiwsCoordinator.disableNonExecutableMounted(mount);
            } else {
                CiwsCoordinator.setEnabled(level, mount, enabled);
            }
            setValue(enabled ? 1 : 0);
            mount.sendData();
            tell(serverPlayer, enabled ? "cmi.control.ciws.enabled" : "cmi.control.ciws.disabled");
        }

        private void refreshValue() {
            var data = mount.getPersistentData();
            // A malformed present flag is treated as controlled/unsafe and may only be cleared by the owner.
            setValue(data.contains(CIWS_MODE) && (!data.contains(CIWS_MODE, Tag.TAG_BYTE) || data.getBoolean(CIWS_MODE)) ? 1 : 0);
        }
    }
}
