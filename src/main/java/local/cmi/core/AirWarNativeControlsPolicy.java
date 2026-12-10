package local.cmi.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** Pure, fail-closed policy seams used by the optional Air War server adapters. */
public final class AirWarNativeControlsPolicy {
    public static final int MAX_LINKED_ENGINES = 64;
    public static final int MAX_AA_FILTER_ENTRIES = 128;
    public static final int MAX_AA_FILTER_ENTRY_LENGTH = 256;
    public static final int MAX_AA_FILTER_TOTAL_LENGTH = 4096;
    public static final long SELECTION_TTL_TICKS = 6000L;
    /** Five minutes idle, renewed by each currently authorized server operation; never a persistent grant. */
    public static final long CONTROLLER_SESSION_TTL_TICKS = 6000L;

    private static final Set<String> LAND_COMPONENTS = Set.of(
            "create_the_air_wars:anti_aircraft_launcher",
            "create_the_air_wars:rocket_data_link",
            "create_the_air_wars:rocket_engine");

    private AirWarNativeControlsPolicy() {}

    public static boolean placementCaptureType(String registryId) {
        return registryId != null && LAND_COMPONENTS.contains(registryId);
    }

    public static boolean airWarComponent(String registryId) {
        return placementCaptureType(registryId);
    }

    public static boolean antiAircraftType(String registryId) {
        return "create_the_air_wars:anti_aircraft_launcher".equals(registryId);
    }

    public static boolean dataLinkType(String registryId) {
        return "create_the_air_wars:rocket_data_link".equals(registryId);
    }

    public static boolean rocketEngineType(String registryId) {
        return "create_the_air_wars:rocket_engine".equals(registryId);
    }

    /** Reject malformed and oversized payloads without changing the original native filter values. */
    public static boolean validAntiAircraftFilter(List<String> targets) {
        if (targets == null || targets.size() > MAX_AA_FILTER_ENTRIES) return false;
        long total = 0;
        for (String value : targets) {
            if (value == null || value.length() > MAX_AA_FILTER_ENTRY_LENGTH) return false;
            total += value.length();
            if (total > MAX_AA_FILTER_TOTAL_LENGTH) return false;
        }
        return true;
    }

    /** A temporary tool selection is valid only for its exact hand, stack, dimension and lifetime. */
    public static boolean selectionSessionMatches(boolean present, boolean sameStack, boolean sameHand,
                                                   boolean sameDimension, long now, long createdAt) {
        return present && sameStack && sameHand && sameDimension && now >= createdAt &&
                now - createdAt <= SELECTION_TTL_TICKS;
    }

    /** Controller sessions are bounded and are renewed only after a current, authorized operation. */
    public static boolean controllerSessionMatches(boolean present, boolean sameDimension, boolean samePosition,
                                                    boolean sameComponent, boolean sameOwner, long now,
                                                    long lastActivityTick) {
        return present && sameDimension && samePosition && sameComponent && sameOwner &&
                now >= lastActivityTick && now - lastActivityTick <= CONTROLLER_SESSION_TTL_TICKS;
    }

    /** A duplicate native coordinate may be refreshed, but a new one must fit and be recordable first. */
    public static boolean canAddLinkedEngine(int existingCount, boolean alreadyLinked, boolean identityRecordable) {
        return existingCount >= 0 && existingCount <= MAX_LINKED_ENGINES && identityRecordable &&
                (alreadyLinked || existingCount < MAX_LINKED_ENGINES);
    }

    public static boolean manualControllerActionAllowed(boolean authorizedOwnerSession, boolean starting,
                                                        boolean allLinksCurrent) {
        return authorizedOwnerSession && (!starting || allLinksCurrent);
    }

    public static boolean mayRemoveNativeLink(boolean authorizedOwnerSession, boolean listedByController) {
        return authorizedOwnerSession && listedByController;
    }

    public static boolean powerUpdateRequiresCompleteLinks(int power) {
        return power != 0;
    }

    public static boolean currentEndpointMayAct(boolean listedByNativeController, boolean currentIdentity,
                                                boolean ownerContractMatches) {
        return listedByNativeController && currentIdentity && ownerContractMatches;
    }

    /** Avoid even querying a target coordinate until its chunk is already loaded and its link record is current. */
    public static boolean mayResolveLinkedEndpoint(boolean chunkAlreadyLoaded, boolean linkRecordCurrent) {
        return chunkAlreadyLoaded && linkRecordCurrent;
    }

    /** Native provisional links must remain a one-to-one match with the selected endpoint snapshot. */
    public static boolean placementLinksMatch(List<BlockPos> currentNativePositions,
                                              List<BlockPos> expectedNativePositions,
                                              Set<BlockPos> selectedPositions) {
        if (currentNativePositions == null || expectedNativePositions == null || selectedPositions == null ||
                currentNativePositions.size() > MAX_LINKED_ENGINES ||
                expectedNativePositions.size() > MAX_LINKED_ENGINES) return false;
        Set<BlockPos> current = new HashSet<>();
        Set<BlockPos> expected = new HashSet<>();
        for (BlockPos position : currentNativePositions)
            if (position == null || !current.add(position.immutable())) return false;
        for (BlockPos position : expectedNativePositions)
            if (position == null || !expected.add(position.immutable())) return false;
        return current.equals(expected) && selectedCoordinatesMatch(expectedNativePositions, selectedPositions);
    }

    /** The controller's native coordinate list is not authority without matching identities at both ends. */
    public static boolean linkIdentityMatches(boolean nativeLinked, boolean loaded, boolean exactEngineType,
                                              boolean engineOwnerConfirmed, UUID expectedLinkOwner,
                                              UUID controllerOwner, UUID engineOwner,
                                              UUID expectedEngineId, UUID currentEngineId,
                                              ResourceLocation expectedDimension, ResourceLocation currentDimension,
                                              UUID expectedControllerId, UUID currentControllerId) {
        return nativeLinked && loaded && exactEngineType && engineOwnerConfirmed && expectedLinkOwner != null &&
                expectedLinkOwner.equals(controllerOwner) && expectedLinkOwner.equals(engineOwner) &&
                expectedEngineId != null && expectedEngineId.equals(currentEngineId) &&
                expectedDimension != null && expectedDimension.equals(currentDimension) &&
                expectedControllerId != null && expectedControllerId.equals(currentControllerId);
    }

    /** Compatibility overload for callers that have no separately persisted owner field. */
    public static boolean linkIdentityMatches(boolean nativeLinked, boolean loaded, boolean exactEngineType,
                                              boolean engineOwnerConfirmed, UUID controllerOwner,
                                              UUID engineOwner, UUID expectedEngineId, UUID currentEngineId,
                                              ResourceLocation expectedDimension, ResourceLocation currentDimension,
                                              UUID expectedControllerId, UUID currentControllerId) {
        return linkIdentityMatches(nativeLinked, loaded, exactEngineType, engineOwnerConfirmed, controllerOwner,
                controllerOwner, engineOwner, expectedEngineId, currentEngineId, expectedDimension,
                currentDimension, expectedControllerId, currentControllerId);
    }

    /** This gate is used after the native filter, immediately before Air War's launch call. */
    public static boolean targetActionAllowed(boolean nativeFilterAccepted, boolean launcherOwnerConfirmed,
                                               boolean targetCurrent, boolean sameDimension,
                                               boolean targetInSable, boolean protectedPlayer,
                                               boolean projectile, boolean neutralizationAllowed,
                                               boolean combatAllowed) {
        if (!nativeFilterAccepted || !launcherOwnerConfirmed || !targetCurrent || !sameDimension ||
                targetInSable || protectedPlayer) return false;
        return projectile ? neutralizationAllowed : combatAllowed;
    }

    /** The final native launch call must still refer to the live server component and its exact position. */
    public static boolean launchContextMatches(boolean sameWorld, boolean exactLauncherPosition) {
        return sameWorld && exactLauncherPosition;
    }

    /** A native placement scope may affect only its chosen position after it contains a new component instance. */
    public static boolean placementTargetMatches(boolean committed, boolean exactPosition,
                                                boolean sameInstanceAsBefore) {
        return committed && exactPosition && !sameInstanceAsBefore;
    }

    /** Selection coordinates must have a one-to-one match with the short-lived, authenticated session. */
    public static boolean selectedCoordinatesMatch(List<BlockPos> nativePositions, Set<BlockPos> sessionPositions) {
        if (nativePositions == null || sessionPositions == null || nativePositions.size() > MAX_LINKED_ENGINES ||
                nativePositions.size() != sessionPositions.size()) return false;
        Set<BlockPos> unique = new HashSet<>();
        for (BlockPos position : nativePositions) {
            if (position == null || !unique.add(position.immutable()) || !sessionPositions.contains(position)) return false;
        }
        return true;
    }
}
