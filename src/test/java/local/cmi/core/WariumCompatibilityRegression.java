package local.cmi.core;

import java.util.UUID;
import local.cmi.missiles.RadarSpearLockPolicy;
import local.cmi.missiles.RadarSpearMode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.gui.menu.GhostItemMenu;
import com.wariumce.block.entity.EmptyMissileHardpointBlockEntity;
import com.wariumce.block.entity.RadarSpearMissileHardpointBlockEntity;
import dev.lumareth.moremissiles.block.entity.HardpointBlockEntity;
import dev.lumareth.moremissiles.block.entity.HunterHardpointBlockEntity;
import dev.lumareth.moremissiles.block.entity.InternalHardpointBlockEntity;
import dev.lumareth.moremissiles.block.entity.WingtipHardpointBlockEntity;
import dev.lumareth.moremissiles.compat.createradars.block.entities.RadarControlNodeBlockEntity;
import dev.lumareth.moremissiles.compat.createradars.menu.RadarControlNodeMenu;
import dev.lumareth.moremissiles.entity.HunterSpearMissileEntity;
import dev.lumareth.moremissiles.item.item.RadarToolkitItem;

/** Deterministic checks against the pinned Warium and Better Missiles compatibility boundary. */
public final class WariumCompatibilityRegression {
    private static int assertions;
    private static final UUID OWNER = UUID.fromString("d5b0a738-4062-4db1-a4b8-900b610d489a");
    private static final UUID OTHER = UUID.fromString("19c1909a-ce5d-4bb9-9bc9-519eb79e3709");
    private static final UUID CONTROLLER = UUID.fromString("18947c3e-c4f3-451d-8564-d349e2a41fc8");
    private static final UUID EMITTER = UUID.fromString("f4c5a9ea-80cd-4faf-8d1b-a50f9463333e");

    private WariumCompatibilityRegression() {}

    public static void main(String[] args) {
        wariumProjectileBoundary();
        betterMissilesAttributionBoundary();
        nativeClassContracts();
        radarSpearComponentState();
        radarBindingRevocation();
        lockFreshness();
        System.out.println("Warium compatibility regression passed: " + assertions + " assertions");
    }

    private static void wariumProjectileBoundary() {
        String[] recognized = {
                "wariumce:fire_spear_rocket_projectile", "wariumce:radar_spear_missile_projectile",
                "wariumce:seeker_spear_missile_projectile", "wariumce:large_rocket",
                "wariumce:cluster_rocket", "wariumce:ir_missile"
        };
        for (String id : recognized) {
            check(CombatServices.projectileClassification(AbstractArrow.class, id, true, null),
                    "the existing Warium projectile allowlist recognizes " + id);
            check(CombatServices.neutralizableClassification(id, AbstractArrow.class, true),
                    "the existing Warium neutralization entries remain unchanged for " + id);
        }
        String unlisted = "wariumce:strike_spear_projectile";
        check(!CombatServices.projectileClassification(AbstractArrow.class, unlisted, true, null),
                "Strike Spear is not inferred compatible from its Warium family");
        check(!CombatServices.neutralizableClassification(unlisted, AbstractArrow.class, true),
                "an unlisted Warium projectile does not gain neutralization authority");
    }

    private static void betterMissilesAttributionBoundary() {
        Class<?> hunter = HunterSpearMissileEntity.class;
        String id = "more_missiles:hunter_spear_missile";
        check(AbstractArrow.class.isAssignableFrom(hunter) && Projectile.class.isAssignableFrom(hunter),
                "the pinned Hunter Spear is a vanilla projectile family");
        check(!CombatServices.projectileClassification(hunter, id, true, null),
                "a Better Missiles projectile without CMI attribution is not promoted to a military contact");
        CompoundTag incomplete = new CompoundTag();
        incomplete.putUUID("cmiOwner", OWNER);
        incomplete.putInt("cmiLaunchAttributionVersion", 1);
        check(!CombatServices.projectileClassification(hunter, id, true, incomplete),
                "an incomplete CMI launch tuple does not identify the Better Missiles projectile");
        CompoundTag attributed = new CompoundTag();
        check(CombatServices.recordLaunchAttribution(attributed, new Actor(OWNER, "", null), true,
                        tag -> CombatServices.markLaunchAttribution(tag, true)) &&
                        CombatServices.projectileClassification(hunter, id, true, attributed),
                "the production attribution contract can identify a vanilla projectile only with a complete marked tuple");
        check(!CombatServices.neutralizableClassification(id, hunter, true),
                "attribution-based recognition does not add Better Missiles to the neutralization whitelist");
    }

    private static void nativeClassContracts() {
        check(RadarControlNodeBlockEntity.class.getSuperclass() == SmartBlockEntity.class &&
                        MenuProvider.class.isAssignableFrom(RadarControlNodeBlockEntity.class),
                "Better Missiles supplies an original Create SmartBlockEntity menu provider");
        check(GhostItemMenu.class.isAssignableFrom(RadarControlNodeMenu.class),
                "the Radar Control Node uses its original Create GhostItemMenu");
        check(Item.class.isAssignableFrom(RadarToolkitItem.class),
                "the original Radar Toolkit remains the native link/configuration item");
        check(BlockEntity.class.isAssignableFrom(HardpointBlockEntity.class) &&
                        HardpointBlockEntity.class.isAssignableFrom(HunterHardpointBlockEntity.class) &&
                        HardpointBlockEntity.class.isAssignableFrom(InternalHardpointBlockEntity.class) &&
                        BlockEntity.class.isAssignableFrom(WingtipHardpointBlockEntity.class),
                "external/internal hardpoints and wingtip use distinct native component families");
        check(!RadarSpearMissileHardpointBlockEntity.class.equals(EmptyMissileHardpointBlockEntity.class),
                "Warium loaded and empty Radar Spear components remain distinct types");
    }

    private static void radarSpearComponentState() {
        CompoundTag componentData = new CompoundTag();
        componentData.putString("wariumField", "preserved");
        check(NativeConfigurationService.writeRadarSpearProfileValue(componentData, "explosive_sable", OWNER),
                "only an existing Radar Spear profile can be written through the production helper");
        check(NativeConfigurationService.validRadarSpearProfile(componentData.getString("cmiRadarProfile")) &&
                        componentData.getBoolean("cmiManaged") && componentData.getUUID("cmiOwner").equals(OWNER) &&
                        componentData.getString("wariumField").equals("preserved"),
                "profile persistence preserves unrelated component data and binds the existing owner");
        check(!NativeConfigurationService.writeRadarSpearProfileValue(componentData, "interceptor", OWNER) &&
                        !NativeConfigurationService.validRadarSpearProfile("unlisted_profile"),
                "unsupported profiles remain rejected");
        LandComponentOwnership.Resolution loaded = LandComponentOwnership.resolveWorld(
                true, false, null, "", componentData);
        check(loaded.confirmed() && OWNER.equals(loaded.actor().owner()),
                "current hardpoint identity resolves from its own persisted component data");
        check(!LandComponentOwnership.resolveWorld(false, false, null, "", componentData).confirmed(),
                "a stale coordinate without its current component cannot preserve authority");
        check(LandComponentOwnership.resolveWorld(true, true, OTHER, "", componentData).conflict(),
                "contradictory native and CMI owners fail closed");
        RadarSpearMode.LaunchMode loadedMode = RadarSpearMode.launchMode(componentData);
        check(loadedMode == RadarSpearMode.LaunchMode.REQUESTED,
                "the existing explicit managed marker remains the only mode request");
    }

    private static void radarBindingRevocation() {
        check(NativeRadarNetworkBinding.ownersMatch(OWNER, OWNER, OWNER),
                "the current CMI binding requires matching consumer, controller and radar owners");
        check(!NativeRadarNetworkBinding.ownersMatch(OWNER, OTHER, OWNER) &&
                        !NativeRadarNetworkBinding.ownersMatch(OWNER, OWNER, OTHER),
                "a current ownership change at either endpoint revokes the CMI Radar Spear binding");
        CompoundTag binding = new CompoundTag();
        check(NativeRadarNetworkBinding.writeBindingIdentity(binding, OWNER, CONTROLLER, EMITTER) &&
                        NativeRadarNetworkBinding.storedBindingIdentityMatches(binding, OWNER, CONTROLLER, EMITTER),
                "the physical CMI Radar Spear reference is valid only while owner/controller/emitter identities match");
        check(!NativeRadarNetworkBinding.storedBindingIdentityMatches(binding, OWNER, OTHER, EMITTER) &&
                        !NativeRadarNetworkBinding.storedBindingIdentityMatches(binding, OWNER, CONTROLLER, OTHER),
                "controller or radar replacement invalidates the prior physical reference");
    }

    private static void lockFreshness() {
        UUID target = UUID.fromString("36f17cf5-d7f6-4e5f-a97a-c06cc869f2b4");
        RadarSpearLockPolicy.Candidate first = new RadarSpearLockPolicy.Candidate(target, 16, 100);
        RadarSpearLockPolicy.Lock one = RadarSpearLockPolicy.observe(RadarSpearLockPolicy.Lock.empty(), first);
        check(!RadarSpearLockPolicy.locked(one) && RadarSpearLockPolicy.fresh(101, 100),
                "one recent sample cannot fire without the existing second sample");
        RadarSpearLockPolicy.Lock repeated = RadarSpearLockPolicy.observe(one, first);
        check(!RadarSpearLockPolicy.locked(repeated),
                "a repeated radar tick does not count as a distinct lock sample");
        RadarSpearLockPolicy.Lock two = RadarSpearLockPolicy.observe(one,
                new RadarSpearLockPolicy.Candidate(target, 16, 101));
        check(RadarSpearLockPolicy.locked(two) && RadarSpearLockPolicy.shouldFire(two, 100) &&
                        !RadarSpearLockPolicy.fresh(103, 100),
                "a lock requires fresh distinct samples and permits only a new sample to fire");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
