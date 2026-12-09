package local.cmi.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import local.cmi.weapons.WeaponAdapters;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.item.ItemEntity;
import rbasamoyai.createbigcannons.cannon_control.contraption.MountedAutocannonContraption;
import rbasamoyai.createbigcannons.cannon_control.contraption.MountedBigCannonContraption;
import riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedMediumcannonContraption;
import riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedMunitionsLauncherContraption;
import riftyboi.cbcmodernwarfare.cannon_control.contraption.MountedRotarycannonContraption;

/** Deterministic checks for the pinned CBC family adapters; does not start Minecraft. */
public final class CBCCompatibilityRegression {
    private static int assertions;
    private static final UUID OWNER = UUID.fromString("19b0c9b7-a722-42e1-8670-50750970f0e1");
    private static final UUID OTHER = UUID.fromString("61edbe19-dda1-47af-9bc8-890a32602c6f");
    private static final UUID CONTROLLER = UUID.fromString("172c57e8-1a8d-46da-aabc-360a3d8b0f85");
    private static final UUID RADAR = UUID.fromString("dbb60fe8-9d61-40db-aac9-091573af20c7");

    private CBCCompatibilityRegression() {}

    public static void main(String[] args) throws Exception {
        projectileFamilies();
        firingAndNeutralization();
        radarAuthority();
        componentIdentity();
        System.out.println("CBC compatibility regression passed: " + assertions + " assertions");
    }

    private static void projectileFamilies() {
        check(CombatServices.projectileClassification(
                        rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile.class, "cbc:round", false, null),
                "CBC cannon projectile family is recognized independent of registry name");
        check(CombatServices.projectileClassification(net.ato.shupapium.entities.IRSeekerBCProjectile.class,
                        "shupapium:ir_seeker", false, null),
                "CBC Warium CE fuzed big-cannon seeker inherits the CBC projectile contract");
        check(CombatServices.projectileClassification(
                        riftyboi.cbcmodernwarfare.munitions.contraptions.MunitionsPhysicsContraptionEntity.class,
                        "cbcmodernwarfare:missile", false, null),
                "Neo Warfare guided contraption munition is recognized although it is not Projectile");

        String[] nativeWariumIds = { "wariumce:fire_spear_rocket_projectile", "wariumce:radar_spear_missile_projectile",
                "wariumce:seeker_spear_missile_projectile", "wariumce:large_rocket", "wariumce:cluster_rocket",
                "wariumce:ir_missile" };
        for (String id : nativeWariumIds)
            check(CombatServices.projectileClassification(AbstractArrow.class, id, true, null),
                    "pinned Warium entity id remains recognized: " + id);
        check(!CombatServices.projectileClassification(AbstractArrow.class, "example:unknown_projectile", true, null),
                "an unknown projectile id is not inferred compatible");
        check(!CombatServices.projectileClassification(AbstractArrow.class, "shupapium:autocannon_round", true, null),
                "CBC Warium CE autocannon arrows require accredited launch provenance");
        check(!CombatServices.projectileClassification(AbstractArrow.class, "minecraft:arrow", true, null),
                "ordinary arrows are not globally promoted to military contacts");
    }

    private static void firingAndNeutralization() throws Exception {
        check(!WeaponAdapters.validLifetime(0, 1200) && WeaponAdapters.validLifetime(1, 1200) &&
                        !WeaponAdapters.validLifetime(1201, 1200),
                "a missing native Neo Warfare Medium lifetime remains fail-closed for trajectory and CIWS gates");
        check(WeaponAdapters.supportsCiwsContraption(MountedAutocannonContraption.class) &&
                        !WeaponAdapters.supportsCiwsContraption(MountedMediumcannonContraption.class) &&
                        WeaponAdapters.supportsCiwsContraption(MountedRotarycannonContraption.class),
                "CIWS accepts only exact families with verified lifetime and loadout metadata");
        check(!WeaponAdapters.supportsCiwsContraption(MountedBigCannonContraption.class) &&
                        !WeaponAdapters.supportsCiwsContraption(MountedMunitionsLauncherContraption.class) &&
                        !WeaponAdapters.supportsCiwsContraption(net.ato.shupapium.cannons.MountedShupapiumACContraption.class),
                "big cannons, guided launchers and CBC Warium CE autocannons do not gain CIWS authority");

        CompoundTag launch = new CompoundTag();
        Actor actor = new Actor(OWNER, "", null);
        check(CombatServices.recordLaunchAttribution(launch, actor, true,
                        tag -> CombatServices.markLaunchAttribution(tag, true)),
                "a confirmed fireShot scope can write versioned attribution for the native Shupapium AbstractArrow");
        check(CombatServices.projectileClassification(AbstractArrow.class, "minecraft:arrow", true, launch),
                "only the complete CMI-attributed native projectile joins the military contact set");
        check(!CombatServices.projectileClassification(ItemEntity.class, "minecraft:item", false, launch),
                "an attributed non-projectile side effect is not treated as ammunition");
        CompoundTag incomplete = new CompoundTag();
        incomplete.putUUID("cmiOwner", OWNER);
        incomplete.putString("cmiIff", "");
        check(!CombatServices.projectileClassification(AbstractArrow.class, "minecraft:arrow", true, incomplete),
                "an incomplete legacy owner tuple cannot promote an arrow into a contact");
        check(!CombatServices.neutralizableClassification("minecraft:arrow", AbstractArrow.class, true) &&
                        CombatServices.neutralizableClassification("cbc:ap_projectile",
                                rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile.class, false),
                "attribution-backed recognition does not expand the pre-existing neutralization whitelist");

        String ownershipMixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/safety/ShotOwnershipMixin.java"));
        check(ownershipMixin.contains("net.ato.shupapium.cannons.MountedShupapiumACContraption") &&
                        ownershipMixin.contains("@WrapMethod(method=\"fireShot\")") &&
                        ownershipMixin.contains("finally{ShotContext.pop();}"),
                "the overriding CBC Warium CE fireShot method has its own scoped provenance wrapper");
    }

    private static void radarAuthority() {
        check(NativeRadarNetworkBinding.ownersMatch(OWNER, OWNER, OWNER),
                "controller, radar and consumer are accepted only with one current owner");
        check(!NativeRadarNetworkBinding.ownersMatch(OWNER, OTHER, OWNER) &&
                        !NativeRadarNetworkBinding.ownersMatch(OWNER, OWNER, OTHER) &&
                        !NativeRadarNetworkBinding.ownersMatch(null, OWNER, OWNER),
                "controller, radar or consumer ownership changes revoke the native radar binding");
        check(NativeRadarNetworkBinding.bindingIdentityMatches(OWNER, OWNER, CONTROLLER, CONTROLLER, RADAR, RADAR),
                "a persisted owner/controller-generation/radar-emitter tuple remains current");
        check(!NativeRadarNetworkBinding.bindingIdentityMatches(OWNER, OWNER, CONTROLLER, OTHER, RADAR, RADAR) &&
                        !NativeRadarNetworkBinding.bindingIdentityMatches(OWNER, OWNER, CONTROLLER, CONTROLLER, RADAR, OTHER) &&
                        !NativeRadarNetworkBinding.bindingIdentityMatches(OTHER, OWNER, CONTROLLER, CONTROLLER, RADAR, RADAR),
                "controller replacement, radar replacement and owner changes revoke the old binding");

        CompoundTag tag = new CompoundTag();
        tag.putString("unrelated", "preserved");
        check(NativeRadarNetworkBinding.writeBindingIdentity(tag, OWNER, CONTROLLER, RADAR) &&
                        NativeRadarNetworkBinding.storedBindingIdentityMatches(tag, OWNER, CONTROLLER, RADAR) &&
                        tag.getString("unrelated").equals("preserved"),
                "binding identity persists in the consumer without overwriting unrelated component NBT");
        check(!NativeRadarNetworkBinding.storedBindingIdentityMatches(tag, OTHER, CONTROLLER, RADAR) &&
                        !NativeRadarNetworkBinding.storedBindingIdentityMatches(new CompoundTag(), OWNER, CONTROLLER, RADAR),
                "owner changes and legacy position-only references require a fresh link");
    }

    private static void componentIdentity() {
        CompoundTag component = new CompoundTag();
        component.putUUID("cmiOwner", OWNER);
        component.putString("unrelated", "kept");
        LandComponentOwnership.Resolution current = LandComponentOwnership.resolveWorld(true, false, null, "", component);
        check(current.confirmed() && OWNER.equals(current.actor().owner()),
                "land ownership is read from the current component's own data");
        check(!LandComponentOwnership.resolveWorld(false, false, null, "", component).confirmed(),
                "a coordinate record without a current component cannot provide identity");
        check(LandComponentOwnership.resolveWorld(true, true, OTHER, "", component).conflict() &&
                        !LandComponentOwnership.resolveWorld(true, true, OTHER, "", component).confirmed(),
                "a native owner that conflicts with historical CMI component data remains unauthorized");
        check(LandComponentOwnership.resolveWorld(true, true, OWNER, "", component).confirmed() &&
                        component.getString("unrelated").equals("kept"),
                "a matching native owner preserves valid component data");
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
