package local.cmi.diplomacy;

import dev.ftb.mods.ftbteams.api.event.TeamCollectPropertiesEvent;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import dev.ftb.mods.ftbteams.api.property.TeamProperty;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import local.cmi.core.NeutralizationPolicy;
import local.cmi.core.Relation;
import net.minecraft.nbt.Tag;

/** Deterministic diplomacy policy/property checks; does not start FTB or persist a world. */
public final class FtbDiplomacyRegression {
    private static int assertions;

    private FtbDiplomacyRegression() {}

    public static void main(String[] args) throws Exception {
        UUID observerOwner = id("11111111-1111-4111-8111-111111111111");
        UUID targetOwner = id("22222222-2222-4222-8222-222222222222");
        UUID observerTeam = id("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        UUID targetTeam = id("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
        UUID changedObserverTeam = id("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        Set<UUID> existing = Set.of(observerTeam, targetTeam, changedObserverTeam);

        check(resolve(observerOwner, observerOwner, empty(observerTeam), empty(targetTeam), existing) == Relation.FRIEND,
                "same known owner is FRIEND");
        check(resolve(observerOwner, observerOwner, empty(observerTeam), empty(targetTeam), existing, false, false) == Relation.FRIEND,
                "same-owner identity remains FRIEND even before the FTB manager is available");
        check(resolve(observerOwner, targetOwner, empty(observerTeam), empty(targetTeam), existing, true) == Relation.FRIEND,
                "same effective FTB team is FRIEND");

        var reciprocalObserver = team(observerTeam, Set.of(targetTeam), Set.of(), Set.of(), false);
        var reciprocalTarget = team(targetTeam, Set.of(observerTeam), Set.of(), Set.of(), false);
        check(resolve(observerOwner, targetOwner, reciprocalObserver, reciprocalTarget, existing) == Relation.FRIEND,
                "reciprocal team alliance is FRIEND");
        check(resolve(observerOwner, targetOwner, team(observerTeam, Set.of(targetTeam), Set.of(), Set.of(), false),
                        empty(targetTeam), existing) == Relation.NEUTRAL,
                "a unilateral alliance is not confirmed as FRIEND");

        check(resolve(observerOwner, targetOwner, team(observerTeam, Set.of(), Set.of(targetTeam), Set.of(), false),
                        empty(targetTeam), existing) == Relation.ENEMY,
                "observer team's directed hostility is ENEMY");
        check(resolve(observerOwner, targetOwner, empty(observerTeam),
                        team(targetTeam, Set.of(), Set.of(observerTeam), Set.of(), false), existing) == Relation.NEUTRAL,
                "hostility declared only by the target team does not make it an enemy to the observer");
        check(resolve(observerOwner, targetOwner, empty(observerTeam), empty(targetTeam), existing) == Relation.NEUTRAL,
                "different valid teams without an accredited relation are NEUTRAL");

        check(resolve(null, targetOwner, empty(observerTeam), empty(targetTeam), existing) == Relation.UNKNOWN,
                "missing owner UUID is UNKNOWN");
        check(resolve(observerOwner, targetOwner, empty(observerTeam), empty(targetTeam), existing, false, false) == Relation.UNKNOWN,
                "unavailable FTB manager is UNKNOWN for different owners");
        check(resolve(observerOwner, targetOwner, null, empty(targetTeam), existing) == Relation.UNKNOWN,
                "unresolved effective team is UNKNOWN");
        check(resolve(observerOwner, targetOwner, team(observerTeam, false, Set.of(), Set.of(), Set.of(), false),
                        empty(targetTeam), existing) == Relation.UNKNOWN,
                "deleted/invalid effective team is UNKNOWN");
        check(resolve(observerOwner, targetOwner, empty(observerTeam), empty(targetTeam), Set.of(observerTeam)) == Relation.UNKNOWN,
                "an effective team absent from the manager's team set is UNKNOWN");

        var nativeAllyWithConflict = team(observerTeam, Set.of(targetTeam), Set.of(targetTeam), Set.of(targetTeam), true);
        check(resolve(observerOwner, targetOwner, nativeAllyWithConflict,
                        team(targetTeam, Set.of(), Set.of(observerTeam), Set.of(), false), existing) == Relation.FRIEND,
                "native FTB ALLY rank takes precedence over contradictory declarations");
        check(resolve(observerOwner, targetOwner, empty(observerTeam),
                        team(targetTeam, Set.of(), Set.of(), Set.of(), false), existing) == Relation.NEUTRAL,
                "a non-ALLY FTB player rank alone is not inter-team hostility");

        check(resolve(observerOwner, targetOwner,
                        team(observerTeam, Set.of(), Set.of(targetTeam), Set.of(), false),
                        team(targetTeam, Set.of(observerTeam), Set.of(), Set.of(), false), existing) == Relation.NEUTRAL,
                "hostility conflicting with an alliance does not return ENEMY");
        check(resolve(observerOwner, targetOwner,
                        team(observerTeam, Set.of(), Set.of(), Set.of(targetTeam), false), empty(targetTeam), existing) == Relation.NEUTRAL,
                "same-team ally and hostile declarations are detected as contradictory");

        String targetText = targetTeam.toString();
        String selfText = observerTeam.toString();
        String deletedText = id("dddddddd-dddd-4ddd-8ddd-dddddddddddd").toString();
        check(FtbDiplomacyProperties.classifyReference(targetText, observerTeam, existing).kind() ==
                        FtbDiplomacyProperties.ReferenceKind.CURRENT,
                "canonical UUID for a current team is classified as active");
        check(FtbDiplomacyProperties.classifyReference(deletedText, observerTeam, existing).kind() ==
                        FtbDiplomacyProperties.ReferenceKind.DELETED,
                "canonical UUID for a deleted team is classified without deleting its stored value");
        check(FtbDiplomacyProperties.classifyReference("not-a-uuid", observerTeam, existing).kind() ==
                        FtbDiplomacyProperties.ReferenceKind.MALFORMED,
                "malformed UUID is distinguished from a deleted team");
        check(FtbDiplomacyProperties.classifyReference(selfText, observerTeam, existing).kind() ==
                        FtbDiplomacyProperties.ReferenceKind.SELF,
                "self-team references are rejected as authority");
        var normalized = FtbDiplomacyProperties.normalize(
                Arrays.asList(targetText, targetText, selfText, targetText.toUpperCase(), "not-a-uuid", deletedText),
                List.of(targetText), observerTeam, existing);
        check(normalized.allied().equals(Set.of(targetTeam)) && normalized.allied().size() == 1,
                "UUID validation rejects malformed, uppercase noncanonical, self, stale, and duplicate references");
        check(normalized.contradictory().equals(Set.of(targetTeam)),
                "normalization detects a team declared in both alliance and hostility properties");
        check(normalized.allied().contains(targetTeam) && normalized.allied().size() == 1,
                "stale and malformed references do not suppress a separate valid alliance");
        var persistedValues = FtbDiplomacyProperties.canonicalValues(normalized);
        check(persistedValues.allied().isEmpty() && persistedValues.hostile().isEmpty(),
                "FTB writes omit contradictory declarations instead of persisting ambiguous values");
        var validPersisted = FtbDiplomacyProperties.canonicalValues(
                FtbDiplomacyProperties.normalize(List.of(targetText), List.of(), observerTeam, existing));
        check(validPersisted.allied().equals(Set.of(targetText)) &&
                        validPersisted.allied().stream().allMatch(value -> id(value).toString().equals(value)) &&
                        validPersisted.hostile().stream().allMatch(value -> id(value).toString().equals(value)),
                "FTB writes contain only canonical UUID strings");

        var renamedObserver = team(observerTeam, Set.of(targetTeam), Set.of(), Set.of(), false);
        var renamedTarget = team(targetTeam, Set.of(observerTeam), Set.of(), Set.of(), false);
        check(resolve(observerOwner, targetOwner, renamedObserver, renamedTarget, existing) == Relation.FRIEND,
                "team display names are not part of relation identity; stable UUIDs retain the alliance");
        check(resolve(observerOwner, targetOwner,
                        team(changedObserverTeam, Set.of(), Set.of(), Set.of(), false), empty(targetTeam), existing) == Relation.NEUTRAL,
                "a player's current effective team is resolved anew after a faction change");

        propertiesAndSerialization(targetTeam);

        check(!NeutralizationPolicy.allows("projectexplosive:unlisted_future_bomb", true) &&
                        !NeutralizationPolicy.allows("projectexplosive:small_bomb", true) &&
                        NeutralizationPolicy.allows("createbigcannons:autocannon_bullet", true) &&
                        NeutralizationPolicy.allows("wariumce:radar_spear_missile_projectile", true),
                "diplomacy foundation adds no neutralization permissions");

        String adapterSource = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java"));
        String modSource = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        check(adapterSource.contains("getTeamForPlayerID(owner)") && !adapterSource.contains("getPlayerTeamForPlayerID"),
                "production always resolves the effective team rather than a personal team");
        check(adapterSource.contains("getTeamByID(mapped.getId())") && adapterSource.contains("arePlayersInSameTeam") &&
                        adapterSource.contains("getRankForPlayer(otherOwner) == TeamRank.ALLY") &&
                        adapterSource.contains("assessPair") && adapterSource.contains("getTeamByID(id)"),
                "production validates current FTB teams with direct IDs and its public membership and rank APIs");
        check(!adapterSource.contains("TeamRank.ENEMY"),
                "production never interprets an individual ENEMY rank as team-wide war");
        check(!adapterSource.contains("getName()") && modSource.contains("FtbDiplomacyProperties.register()"),
                "team names are not identifiers and properties register during CMI construction");
        String propertiesSource = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyProperties.java"));
        check(propertiesSource.contains("team.setProperty(ALLIED_TEAMS, values.allied())") &&
                        propertiesSource.contains("team.setProperty(HOSTILE_TEAMS, values.hostile())"),
                "validated diplomacy values are persisted via FTB Team.setProperty");
        check(Files.readString(Path.of("src/main/java/local/cmi/core/CombatServices.java")).contains("FtbDiplomacyAdapter.assessPair(") &&
                        !modSource.contains("hostileuuid"),
                "active CombatServices uses current pairwise FTB facts and the legacy hostility command is absent");

        System.out.println("FTB diplomacy regression passed: " + assertions + " deterministic assertions");
    }

    private static void propertiesAndSerialization(UUID targetTeam) {
        check("create_military_integration:allied_teams".equals(FtbDiplomacyProperties.ALLIED_TEAMS.getId().toString()),
                "allied property has the approved ID");
        check("create_military_integration:hostile_teams".equals(FtbDiplomacyProperties.HOSTILE_TEAMS.getId().toString()),
                "hostile property has the approved ID");
        check("create_military_integration:territorial_policy".equals(FtbDiplomacyProperties.TERRITORIAL_POLICY.getId().toString()),
                "territorial policy uses its approved FTB property ID");
        check(FtbDiplomacyProperties.ALLIED_TEAMS.getDefaultValue().isEmpty() &&
                        FtbDiplomacyProperties.HOSTILE_TEAMS.getDefaultValue().isEmpty(),
                "both FTB StringSetProperties default to empty sets");
        check(!FtbDiplomacyProperties.ALLIED_TEAMS.isPlayerEditable() &&
                        !FtbDiplomacyProperties.HOSTILE_TEAMS.isPlayerEditable() &&
                        !FtbDiplomacyProperties.TERRITORIAL_POLICY.isPlayerEditable(),
                "generic FTB property forms cannot edit diplomacy declarations or territorial policy");
        check(FtbDiplomacyProperties.TERRITORIAL_POLICY.getDefaultValue().equals("WARNING") &&
                        FtbDiplomacyProperties.territorialPolicy(null) == FtbDiplomacyProperties.TerritorialPolicy.WARNING &&
                        FtbDiplomacyProperties.TerritorialPolicy.fromStored("unrecognized") ==
                                FtbDiplomacyProperties.TerritorialPolicy.WARNING,
                "new teams and invalid stored policy values fail safely to WARNING");

        FtbDiplomacyProperties.register();
        FtbDiplomacyProperties.register();
        List<TeamProperty<?>> collected = new ArrayList<>();
        TeamEvent.COLLECT_PROPERTIES.invoker().accept(new TeamCollectPropertiesEvent(collected::add));
        check(collected.size() == 3 && collected.contains(FtbDiplomacyProperties.ALLIED_TEAMS) &&
                        collected.contains(FtbDiplomacyProperties.HOSTILE_TEAMS) &&
                        collected.contains(FtbDiplomacyProperties.TERRITORIAL_POLICY),
                "COLLECT_PROPERTIES registers all three properties exactly once despite duplicate initialization calls");

        Set<String> value = Set.of(targetTeam.toString());
        Tag encoded = FtbDiplomacyProperties.ALLIED_TEAMS.toNBT(value);
        check(FtbDiplomacyProperties.ALLIED_TEAMS.fromNBT(encoded).orElse(Set.of()).equals(value),
                "FTB StringSetProperty NBT serializer round-trips canonical UUID values");
        Tag policyEncoded = FtbDiplomacyProperties.TERRITORIAL_POLICY.toNBT("DEFENSIVE");
        check(FtbDiplomacyProperties.TERRITORIAL_POLICY.fromNBT(policyEncoded).orElse("WARNING").equals("DEFENSIVE"),
                "FTB StringProperty NBT serializer preserves a territorial policy value");
    }

    private static Relation resolve(UUID observerOwner, UUID targetOwner, FtbDiplomacyAdapter.TeamSnapshot observer,
                                    FtbDiplomacyAdapter.TeamSnapshot target, Set<UUID> existing) {
        return resolve(observerOwner, targetOwner, observer, target, existing, false);
    }

    private static Relation resolve(UUID observerOwner, UUID targetOwner, FtbDiplomacyAdapter.TeamSnapshot observer,
                                    FtbDiplomacyAdapter.TeamSnapshot target, Set<UUID> existing, boolean sameTeam) {
        return FtbDiplomacyAdapter.resolveSnapshots(observerOwner, targetOwner, true, sameTeam, observer, target, existing);
    }

    private static Relation resolve(UUID observerOwner, UUID targetOwner, FtbDiplomacyAdapter.TeamSnapshot observer,
                                    FtbDiplomacyAdapter.TeamSnapshot target, Set<UUID> existing, boolean managerLoaded,
                                    boolean sameTeam) {
        return FtbDiplomacyAdapter.resolveSnapshots(observerOwner, targetOwner, managerLoaded, sameTeam, observer, target, existing);
    }

    private static FtbDiplomacyAdapter.TeamSnapshot empty(UUID id) {
        return team(id, true, Set.of(), Set.of(), Set.of(), false);
    }

    private static FtbDiplomacyAdapter.TeamSnapshot team(UUID id, Set<UUID> allies, Set<UUID> hostiles,
                                                          Set<UUID> contradictory, boolean nativeAlly) {
        return team(id, true, allies, hostiles, contradictory, nativeAlly);
    }

    private static FtbDiplomacyAdapter.TeamSnapshot team(UUID id, boolean valid, Set<UUID> allies,
                                                          Set<UUID> hostiles, Set<UUID> contradictory, boolean nativeAlly) {
        return new FtbDiplomacyAdapter.TeamSnapshot(id, valid, allies, hostiles, contradictory, nativeAlly);
    }

    private static UUID id(String value) { return UUID.fromString(value); }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
