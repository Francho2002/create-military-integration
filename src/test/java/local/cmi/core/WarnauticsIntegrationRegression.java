package local.cmi.core;

import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import local.cmi.diplomacy.WarnauticsEffectProtection;

/** Focused deterministic contract regression; it does not start Minecraft or claim runtime validation. */
public final class WarnauticsIntegrationRegression {
    private static int assertions;

    private WarnauticsIntegrationRegression() {}

    public static void main(String[] args) {
        ownershipAndNativeConfigurationBoundary();
        projectileRecognitionAndNeutralizationSeparation();
        targetAuthorizationBoundary();
        entityAndBlockEffectBoundary();
        nativeBombEffectFlows();
        System.out.println("Warnautics integration regression passed: " + assertions + " assertions");
    }

    private static void ownershipAndNativeConfigurationBoundary() {
        String[] captured = {
                "cbc_more_content:aim9", "cbc_more_content:c4", "cbc_more_content:cruise_missile",
                "cbc_more_content:unguided_rocket", "cbc_more_content:rocket_pod",
                "cbc_more_content:hardpoint", "cbc_more_content:missile_launchpad",
                "cbc_more_content:sea_mine", "cbc_more_content:siren"
        };
        for (String id : captured)
            check(NativeComponentOwnershipPolicy.supportsPlacementCaptureId(id),
                    "authenticated placement capture includes exact component " + id);
        for (String id : new String[]{"cbc_more_content:bounding_mine", "cbc_more_content:tripwire",
                "cbc_more_content:blast_debris", "cbc_more_content:unknown"})
            check(!NativeComponentOwnershipPolicy.supportsPlacementCaptureId(id),
                    "auxiliary or unknown type gains no CMI owner " + id);
        check(WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:stationary_radar") &&
                WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:radar_bearing") &&
                WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:network_filterer"),
                "native radar settings accept only the three audited Create: Radars component types");
        check(!WarnauticsNativeControlsPolicy.radarSettingsComponentId("create_radar:unknown"),
                "unknown radar component does not inherit configuration access");
        for (String id : new String[]{"cbc_more_content:small_bomb", "cbc_more_content:sea_bomb",
                "cbc_more_content:large_sea_bomb", "cbc_more_content:medium_bomb",
                "cbc_more_content:large_bomb", "cbc_more_content:moab"})
            check(WarnauticsNativeControlsPolicy.nativeDropBombBlockId(id),
                    "non-BlockEntity bomb retains only its original settings-key route " + id);
        check(!WarnauticsNativeControlsPolicy.nativeDropBombBlockId("cbc_more_content:bounding_mine"),
                "mine is not admitted to the native bomb settings branch");
    }

    private static void projectileRecognitionAndNeutralizationSeparation() {
        Set<String> registeredMunitions = Set.of(
                "cbc_more_content:aim9", "cbc_more_content:c4", "cbc_more_content:cruise_missile",
                "cbc_more_content:unguided_rocket", "cbc_more_content:hydra_70", "cbc_more_content:grenade",
                "cbc_more_content:small_bomb", "cbc_more_content:sea_bomb",
                "cbc_more_content:large_sea_bomb", "cbc_more_content:medium_bomb",
                "cbc_more_content:large_bomb", "cbc_more_content:moab");
        for (String id : registeredMunitions) {
            check(WarnauticsNativeControlsPolicy.projectileId(id), "exact registered munition is recognized " + id);
            check(CombatServices.projectileClassification(Entity.class, id, false, null),
                    "custom Entity munitions remain identifiable as munitions " + id);
            check(!CombatServices.neutralizableClassification(id, Entity.class, true),
                    "recognition does not grant new neutralization authority " + id);
        }
        for (String id : new String[]{"cbc_more_content:tripwire", "cbc_more_content:bounding_mine",
                "cbc_more_content:blast_debris", "cbc_more_content:unregistered"}) {
            check(!WarnauticsNativeControlsPolicy.projectileId(id), "auxiliary entity is not a munition " + id);
            check(!CombatServices.projectileClassification(Entity.class, id, false, null),
                    "auxiliary entity is not recognized as a projectile " + id);
        }
    }

    private static void targetAuthorizationBoundary() {
        check(WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, false, true, false), "current diplomatically authorized entity target may pass");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(false, true, true,
                false, false, false, true, false), "unknown launcher ownership is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, false, true,
                false, false, false, true, false), "stale target identity is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, false,
                false, false, false, true, false), "cross-dimension target is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                true, false, false, true, false), "Sable target remains blocked");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, true, false, true, false), "protected target is denied");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, false, false, false), "unresolved diplomacy does not authorize a launch");
        check(!WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, true, true, false), "projectile targeting requires existing neutralization permission");
        check(WarnauticsNativeControlsPolicy.targetActionAllowed(true, true, true,
                false, false, true, false, true), "projectile gate uses only the existing neutralization decision");
    }

    private static void entityAndBlockEffectBoundary() {
        check(WarnauticsNativeControlsPolicy.knownEntityEffectAllowed(true, true, true, true, true),
                "known effect requires live, current author and current combat permission");
        check(!WarnauticsNativeControlsPolicy.knownEntityEffectAllowed(true, true, true, false, true),
                "unknown author cannot use a combat exception");
        check(!WarnauticsNativeControlsPolicy.knownEntityEffectAllowed(true, true, false, true, true),
                "exhausted per-operation effect budget denies the next check");
        check(WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(true, true, true, false, false),
                "unknown source preserves only loaded unprotected non-player effect behavior");
        check(!WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(true, true, true, true, false),
                "unknown source cannot affect a player");
        check(!WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(true, true, true, false, true),
                "unknown source cannot affect a protected position");
        check(!WarnauticsNativeControlsPolicy.unknownEntityEffectAllowed(false, true, true, false, false),
                "entity-effect mutation is server-thread only");
        check(WarnauticsNativeControlsPolicy.c4FollowUpAllowed(true, true, true, true),
                "C4 follow-up requires same exact operation and successful native block removal");
        check(!WarnauticsNativeControlsPolicy.c4FollowUpAllowed(true, true, true, false),
                "failed or independently rejected C4 removal suppresses dependent explosion");
        check(!WarnauticsNativeControlsPolicy.c4FollowUpAllowed(false, true, true, true),
                "C4 operation without a live scope cannot detonate");
    }

    private static void nativeBombEffectFlows() {
        check(!WarnauticsEffectProtection.skipBlastTarget(false, true),
                "an authorized entity keeps its original native blast flow");
        check(WarnauticsEffectProtection.skipBlastTarget(false, false),
                "an unauthorized entity skips both native damage and impulse effects");
        check(WarnauticsEffectProtection.skipBlastTarget(true, true),
                "native explosion immunity remains authoritative");
        ArrayList<BlockPos> positions = new ArrayList<>(List.of(
                new BlockPos(1, 64, 1), new BlockPos(2, 64, 2), new BlockPos(3, 64, 3)));
        int removed = WarnauticsEffectProtection.removeDeniedExplosionBlocks(positions,
                position -> position.getX() != 2);
        check(removed == 1 && positions.size() == 2 && positions.stream().noneMatch(pos -> pos.getX() == 2),
                "the production finalization filter removes only denied block effects");
        ArrayList<BlockPos> overflow = new ArrayList<>(12_001);
        for (int i = 0; i < 12_001; i++) overflow.add(BlockPos.ZERO);
        check(WarnauticsEffectProtection.removeDeniedExplosionBlocks(overflow, position -> true) == 12_001 &&
                overflow.isEmpty(), "oversized custom explosion mutation lists fail closed");
    }

    private static void check(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }
}
