package local.cmi.diplomacy;

import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamManager;
import dev.ftb.mods.ftbteams.api.event.TeamCollectPropertiesEvent;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import dev.ftb.mods.ftbteams.api.property.StringSetProperty;
import dev.ftb.mods.ftbteams.api.property.StringProperty;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.resources.ResourceLocation;

/** FTB-owned, persistent team properties for CMI diplomacy declarations. */
public final class FtbDiplomacyProperties {
    public static final StringSetProperty ALLIED_TEAMS = property("allied_teams");
    public static final StringSetProperty HOSTILE_TEAMS = property("hostile_teams");
    public static final StringProperty TERRITORIAL_POLICY = territorialPolicyProperty();
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    private FtbDiplomacyProperties() {}

    public enum ReferenceKind { CURRENT, DELETED, MALFORMED, SELF }

    /** Persisted, team-wide territorial stance. Unknown stored values fall back to WARNING. */
    public enum TerritorialPolicy {
        OPEN, WARNING, DEFENSIVE;

        public static TerritorialPolicy fromStored(String value) {
            if (value == null) return WARNING;
            try { return valueOf(value); }
            catch (IllegalArgumentException invalid) { return WARNING; }
        }

        public TerritorialPolicy next() {
            return switch (this) {
                case OPEN -> WARNING;
                case WARNING -> DEFENSIVE;
                case DEFENSIVE -> OPEN;
            };
        }
    }

    public record TeamReference(String rawValue, UUID teamId, ReferenceKind kind) {}

    private static StringSetProperty property(String path) {
        StringSetProperty property = new StringSetProperty(
                ResourceLocation.fromNamespaceAndPath("create_military_integration", path), Set::of);
        property.notPlayerEditable();
        return property;
    }

    private static StringProperty territorialPolicyProperty() {
        StringProperty property = new StringProperty(
                ResourceLocation.fromNamespaceAndPath("create_military_integration", "territorial_policy"),
                TerritorialPolicy.WARNING.name());
        property.notPlayerEditable();
        return property;
    }

    /** Register once during CMI mod construction, before FTB creates server team properties. */
    public static void register() {
        if (REGISTERED.compareAndSet(false, true)) {
            try {
                TeamEvent.COLLECT_PROPERTIES.register(FtbDiplomacyProperties::collect);
            } catch (RuntimeException | Error failure) {
                REGISTERED.set(false);
                throw failure;
            }
        }
    }

    private static void collect(TeamCollectPropertiesEvent event) {
        event.add(ALLIED_TEAMS);
        event.add(HOSTILE_TEAMS);
        event.add(TERRITORIAL_POLICY);
    }

    public static TerritorialPolicy territorialPolicy(Team team) {
        if (team == null) return TerritorialPolicy.WARNING;
        try { return TerritorialPolicy.fromStored(team.getProperty(TERRITORIAL_POLICY)); }
        catch (RuntimeException invalid) { return TerritorialPolicy.WARNING; }
    }

    /** Returns only canonical, existing team UUIDs and records same-team ally/hostile conflicts. */
    public static Declarations normalize(Collection<String> allies, Collection<String> hostiles,
                                         UUID ownTeam, Set<UUID> existingTeams) {
        Set<UUID> validTeams = new LinkedHashSet<>();
        if (existingTeams != null) for (UUID id : existingTeams) if (id != null) validTeams.add(id);
        Set<UUID> validAllies = canonicalIds(allies, ownTeam, validTeams);
        Set<UUID> validHostiles = canonicalIds(hostiles, ownTeam, validTeams);
        Set<UUID> contradictory = new LinkedHashSet<>(validAllies);
        contradictory.retainAll(validHostiles);
        return new Declarations(validAllies, validHostiles, contradictory);
    }

    /** Classifies a stored value without changing or deleting it. Only CURRENT references grant authority. */
    public static TeamReference classifyReference(String raw, UUID ownTeam, Set<UUID> existingTeams) {
        UUID parsed = parseCanonicalUuid(raw);
        if (parsed == null) return new TeamReference(raw, null, ReferenceKind.MALFORMED);
        if (parsed.equals(ownTeam)) return new TeamReference(raw, parsed, ReferenceKind.SELF);
        if (existingTeams == null || !existingTeams.contains(parsed))
            return new TeamReference(raw, parsed, ReferenceKind.DELETED);
        return new TeamReference(raw, parsed, ReferenceKind.CURRENT);
    }

    /** Reads through the FTB Team API; malformed/stale IDs are ignored without rewriting stored data. */
    public static Declarations read(Team team, TeamManager manager) {
        if (team == null || manager == null || team.getId() == null) return Declarations.EMPTY;
        return read(team, manager, validTeamIds(manager.getTeams()));
    }

    /** Reads with a caller's current team snapshot so multi-team resolution does not rescan FTB state. */
    static Declarations read(Team team, TeamManager manager, Set<UUID> existing) {
        if (team == null || manager == null || team.getId() == null || existing == null) return Declarations.EMPTY;
        Set<String> allies = team.getProperty(ALLIED_TEAMS);
        Set<String> hostiles = team.getProperty(HOSTILE_TEAMS);
        return normalize(allies, hostiles, team.getId(), existing);
    }

    /** Persists validated UUID-only declarations through FTB's normal team property lifecycle. */
    public static boolean setDeclarations(Team team, TeamManager manager, Collection<String> allies,
                                          Collection<String> hostiles) {
        if (team == null || manager == null || !team.isValid() || team.getId() == null) return false;
        java.util.Optional<Team> current = manager.getTeamByID(team.getId());
        if (current == null || current.isEmpty() || !current.get().isValid() ||
                !team.getId().equals(current.get().getId())) return false;
        Set<UUID> existing = validTeamIds(manager.getTeams());
        if (!existing.contains(team.getId())) return false;
        PersistedValues values = canonicalValues(normalize(allies, hostiles, team.getId(), existing));
        team.setProperty(ALLIED_TEAMS, values.allied());
        team.setProperty(HOSTILE_TEAMS, values.hostile());
        return true;
    }

    /** Returns canonical strings suitable for Team.setProperty, dropping contradictory pairs. */
    public static PersistedValues canonicalValues(Declarations declarations) {
        if (declarations == null) return new PersistedValues(Set.of(), Set.of());
        Set<UUID> allies = new LinkedHashSet<>(declarations.allied());
        Set<UUID> hostiles = new LinkedHashSet<>(declarations.hostile());
        allies.removeAll(declarations.contradictory());
        hostiles.removeAll(declarations.contradictory());
        return new PersistedValues(toCanonicalStrings(allies), toCanonicalStrings(hostiles));
    }

    static Set<UUID> validTeamIds(Collection<Team> teams) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (teams == null) return Set.of();
        for (Team team : teams) {
            if (team == null || !team.isValid() || team.getId() == null) continue;
            ids.add(team.getId());
        }
        return Set.copyOf(ids);
    }

    private static Set<UUID> canonicalIds(Collection<String> raw, UUID ownTeam, Set<UUID> existingTeams) {
        Set<UUID> result = new LinkedHashSet<>();
        if (raw == null) return Set.of();
        for (String value : raw) {
            TeamReference reference = classifyReference(value, ownTeam, existingTeams);
            if (reference.kind() == ReferenceKind.CURRENT) result.add(reference.teamId());
        }
        return Set.copyOf(result);
    }

    static UUID parseCanonicalUuid(String value) {
        if (value == null) return null;
        try {
            UUID parsed = UUID.fromString(value);
            return parsed.toString().equals(value) ? parsed : null;
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    private static Set<String> toCanonicalStrings(Set<UUID> ids) {
        Set<String> values = new LinkedHashSet<>();
        ids.stream().sorted().map(UUID::toString).forEach(values::add);
        return Set.copyOf(values);
    }

    public record PersistedValues(Set<String> allied, Set<String> hostile) {
        public PersistedValues {
            allied = allied == null ? Set.of() : Set.copyOf(allied);
            hostile = hostile == null ? Set.of() : Set.copyOf(hostile);
        }
    }

    public record Declarations(Set<UUID> allied, Set<UUID> hostile, Set<UUID> contradictory) {
        private static final Declarations EMPTY = new Declarations(Set.of(), Set.of(), Set.of());

        public Declarations {
            allied = allied == null ? Set.of() : Set.copyOf(allied);
            hostile = hostile == null ? Set.of() : Set.copyOf(hostile);
            contradictory = contradictory == null ? Set.of() : Set.copyOf(contradictory);
        }
    }
}
