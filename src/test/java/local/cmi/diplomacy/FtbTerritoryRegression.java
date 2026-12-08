package local.cmi.diplomacy;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.Team;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import local.cmi.core.Actor;
import local.cmi.core.CombatServices;
import local.cmi.core.Relation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/** Deterministic tests of the production FTB territory policy and read-only lookup seam. */
public final class FtbTerritoryRegression {
    private static int assertions;
    private static final UUID OWNER_A = id("10000000-0000-4000-8000-000000000001");
    private static final UUID TEAM_A = id("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
    private static final UUID TEAM_B = id("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
    private static final UUID TEAM_C = id("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
    private static final ChunkPos CHUNK = new ChunkPos(12, -7);

    private FtbTerritoryRegression() {}

    public static void main(String[] args) throws Exception {
        policyDecisions();
        reciprocalWar();
        launchAuthorAccreditation();
        defensiveAuthorization();
        apiLookups();
        scopeCleanup();
        integrations();
        System.out.println("FTB territory regression passed: " + assertions + " deterministic assertions");
    }

    private static void policyDecisions() {
        var unclaimed = FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.UNCLAIMED);
        check(!FtbTerritoryAdapter.protects(unclaimed, Relation.UNKNOWN, FtbTerritoryAdapter.Action.GENERAL),
                "unclaimed territory continues to later checks");
        check(!FtbTerritoryAdapter.protectsExplosion(unclaimed, false), "unclaimed territory is not blocked by CMI territorial policy");

        var own = claimed(true, false, true, true);
        check(FtbTerritoryAdapter.protects(own, Relation.ENEMY, FtbTerritoryAdapter.Action.GENERAL),
                "FTB team member remains protected even with conflicting CMI relation input");
        var nativeAlly = claimed(false, true, true, true);
        check(FtbTerritoryAdapter.protects(nativeAlly, Relation.ENEMY, FtbTerritoryAdapter.Action.PVP),
                "FTB native chunk ally remains protected");
        check(FtbTerritoryAdapter.protects(claimed(false, false, true, true), Relation.FRIEND,
                        FtbTerritoryAdapter.Action.GENERAL), "reciprocally allied faction is protected");
        check(FtbTerritoryAdapter.protects(claimed(false, false, true, true), Relation.NEUTRAL,
                        FtbTerritoryAdapter.Action.GENERAL), "neutral territory blocks managed combat");
        check(!FtbTerritoryAdapter.protects(claimed(false, false, true, true), Relation.ENEMY,
                        FtbTerritoryAdapter.Action.GENERAL), "directed hostility can proceed to combat-specific checks");
        check(FtbTerritoryAdapter.protects(claimed(false, false, true, true), Relation.UNKNOWN,
                        FtbTerritoryAdapter.Action.GENERAL), "unknown relationship is restrictive");

        check(!FtbTerritoryAdapter.protects(claimed(false, false, true, false), Relation.ENEMY,
                        FtbTerritoryAdapter.Action.PVP), "hostile combat still requires FTB allowPVP");
        check(FtbTerritoryAdapter.protects(claimed(false, false, false, true), Relation.ENEMY,
                        FtbTerritoryAdapter.Action.PVP), "FTB PvP denial remains independent of explosion terrain permission");
        check(FtbTerritoryAdapter.protects(claimed(false, false, true, true), Relation.NEUTRAL,
                        FtbTerritoryAdapter.Action.PVP), "neutral claim blocks PvP regardless of allowPVP");

        var deniedExplosions = claimed(false, false, true, false);
        check(FtbTerritoryAdapter.protects(deniedExplosions, Relation.ENEMY,
                        FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN, false),
                "unilateral hostility cannot damage structures");
        check(!FtbTerritoryAdapter.protects(deniedExplosions, Relation.ENEMY,
                        FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN, true),
                "accredited reciprocal war can pass the ordinary FTB explosion denial");
        check(FtbTerritoryAdapter.protects(deniedExplosions, Relation.NEUTRAL,
                        FtbTerritoryAdapter.Action.EXPLOSION_TERRAIN, true),
                "a war exception does not authorize damage to a third neutral faction");
        check(FtbTerritoryAdapter.protectsExplosion(claimed(false, false, true, false), false),
                "unaccredited explosion remains protected by CMI's managed-action policy");
        check(!FtbTerritoryAdapter.protectsExplosion(deniedExplosions, true),
                "war exception does not mutate or depend on FTB allowExplosions configuration");
        check(FtbTerritoryAdapter.protectsExplosion(claimed(false, true, true, false), true),
                "FTB native ally protection outranks the war exception");
        check(FtbTerritoryAdapter.protectsExplosion(
                        FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN), true),
                "claimed territory with unknown owner remains protected");
        check(FtbTerritoryAdapter.protectsExplosion(
                        FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.MANAGER_UNAVAILABLE), true),
                "unavailable territory manager remains protected");

        var deniedOwner = claimed(false, false, true, false);
        check(FtbTerritoryAdapter.allowsStructuralWarDamage(deniedOwner, OWNER_A, true, true, true, true),
                "the common structural contract permits only an accredited current reciprocal-war action");
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(deniedOwner, OWNER_A, false, true, true, true) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(deniedOwner, OWNER_A, true, false, true, true) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(deniedOwner, OWNER_A, true, true, false, true) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(deniedOwner, OWNER_A, true, true, true, false),
                "structural authorization fails closed for missing attribution, dimension, position or current war");
        check(!FtbTerritoryAdapter.allowsStructuralWarDamage(claimed(true, false, true, false), OWNER_A,
                        true, true, true, true) &&
                        !FtbTerritoryAdapter.allowsStructuralWarDamage(claimed(false, true, true, false), OWNER_A,
                                true, true, true, true),
                "structural war authorization never bypasses territory ownership or native allies");

        var ownClaim = claimed(true, true, true, true);
        check(FtbTerritoryAdapter.allowsOwnClaimTransit(ownClaim, true, true, true, false),
                "a confirmed effective member may transit their own claim even when FTB also marks them ally");
        check(!FtbTerritoryAdapter.allowsOwnClaimTransit(ownClaim, false, true, true, false) &&
                        !FtbTerritoryAdapter.allowsOwnClaimTransit(ownClaim, true, false, true, false) &&
                        !FtbTerritoryAdapter.allowsOwnClaimTransit(ownClaim, true, true, false, false) &&
                        !FtbTerritoryAdapter.allowsOwnClaimTransit(ownClaim, true, true, true, true),
                "own-claim transit requires confirmed identity, current target permission, effective team, and no independent block");
        check(!FtbTerritoryAdapter.allowsOwnClaimTransit(claimed(false, true, true, true), true, true, true, false) &&
                        !FtbTerritoryAdapter.allowsOwnClaimTransit(
                                FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.MANAGER_UNAVAILABLE),
                                true, true, true, false),
                "allied claims and unavailable territory state remain blocked for transit");
    }

    private static void reciprocalWar() {
        var aAtWar = snapshot(TEAM_A, Set.of(), Set.of(TEAM_B), Set.of(), false);
        var bAtWar = snapshot(TEAM_B, Set.of(), Set.of(TEAM_A), Set.of(), false);
        check(FtbDiplomacyAdapter.isReciprocalWar(TEAM_A, TEAM_B, aAtWar, bAtWar),
                "only reciprocal hostility establishes war");
        check(!FtbDiplomacyAdapter.isReciprocalWar(TEAM_A, TEAM_B, aAtWar,
                        snapshot(TEAM_B, Set.of(), Set.of(), Set.of(), false)),
                "one-sided hostility is not war");
        check(!FtbDiplomacyAdapter.isReciprocalWar(TEAM_A, TEAM_B, aAtWar,
                        snapshot(TEAM_B, Set.of(TEAM_A), Set.of(TEAM_A), Set.of(TEAM_A), false)),
                "contradictory diplomatic declarations prevent war");
        check(!FtbDiplomacyAdapter.isReciprocalWar(TEAM_A, TEAM_B,
                        snapshot(TEAM_A, Set.of(TEAM_B), Set.of(TEAM_B), Set.of(TEAM_B), false), bAtWar),
                "allied declaration prevents war");
        check(!FtbDiplomacyAdapter.isReciprocalWar(TEAM_A, TEAM_B, aAtWar,
                        snapshot(TEAM_B, Set.of(), Set.of(TEAM_A), Set.of(), true)),
                "native ally evidence prevents war");
        check(!FtbDiplomacyAdapter.isReciprocalWar(TEAM_A, TEAM_A, aAtWar, aAtWar),
                "a team cannot be at war with itself");
        check(!FtbDiplomacyAdapter.isReciprocalWar(TEAM_A, TEAM_C, aAtWar, bAtWar),
                "hostility toward one team does not authorize attacks on a third team");
        check(!FtbDiplomacyAdapter.isReciprocalWar(TEAM_C, TEAM_B, aAtWar, bAtWar),
                "attacker faction changes are resolved against the current team IDs");

        var territory = claimed(false, false, false, false);
        check(FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                        OWNER_A, true, true, true, territory, true)),
                "accredited current-dimension physical chunk in reciprocal war is permitted");
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                        OWNER_A, false, true, true, territory, true)),
                "a bare owner UUID without CMI launch accreditation grants no exception");
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                        OWNER_A, true, false, true, territory, true)),
                "war exception cannot cross dimensions");
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                        OWNER_A, true, true, false, territory, true)),
                "invalid or unloaded physical position fails closed");
        check(!FtbTerritoryExplosionContext.permitsChunk(new FtbTerritoryExplosionContext.TerritoryDecision(
                        OWNER_A, true, true, true, territory, false)),
                "war ending before impact removes the exception");
    }

    private static void launchAuthorAccreditation() {
        var author = new Actor(OWNER_A, "IFF-A", null);
        var launched = new net.minecraft.nbt.CompoundTag();
        launched.putBoolean("cmiManagedShot", true);
        launched.putUUID("cmiOwner", OWNER_A);
        launched.putString("cmiIff", "IFF-A");
        launched.putInt("cmiLaunchAttributionVersion", 1);
        Actor historical = FtbTerritoryExplosionContext.selectAccreditedAuthor(launched, null, false);
        check(historical != null && historical.historicalLaunch() && historical.owner().equals(OWNER_A),
                "a complete accredited launch tuple retains the historical author without consulting current platform ownership");

        var ownerOnly = new net.minecraft.nbt.CompoundTag();
        ownerOnly.putBoolean("cmiManagedShot", true);
        ownerOnly.putUUID("cmiOwner", OWNER_A);
        check(FtbTerritoryExplosionContext.selectAccreditedAuthor(ownerOnly, null, false) == null,
                "an isolated owner UUID cannot authorize a structural exception");
        check(FtbTerritoryExplosionContext.selectAccreditedAuthor(ownerOnly, author, false) == null &&
                        FtbTerritoryExplosionContext.selectAccreditedAuthor(ownerOnly, author, true).equals(author),
                "fallback attribution requires a matching currently confirmed native owner");
        check(FtbTerritoryExplosionContext.selectAccreditedAuthor(launched, new Actor(TEAM_C, "", null), true) == null,
                "a conflicting native shooter invalidates rather than replaces historical attribution");
        launched.putInt("cmiLaunchAttributionVersion", 2);
        check(FtbTerritoryExplosionContext.selectAccreditedAuthor(launched, null, false) == null,
                "unsupported historical attribution versions fail closed");
    }

    private static void apiLookups() {
        AtomicInteger lookups = new AtomicInteger();
        AtomicReference<ClaimedChunk> current = new AtomicReference<>(claim(Level.OVERWORLD, CHUNK, TEAM_B, false, false, true, false));
        AtomicReference<ChunkDimPos> requested = new AtomicReference<>();
        FTBChunksAPI.API api = api(true, pos -> {
            lookups.incrementAndGet(); requested.set(pos);
            if (!pos.dimension().equals(Level.OVERWORLD) || pos.x() != CHUNK.x || pos.z() != CHUNK.z) return null;
            return current.get();
        });

        var loaded = FtbTerritoryAdapter.lookup(api, Level.OVERWORLD, CHUNK, true, OWNER_A);
        check(loaded.status() == FtbTerritoryAdapter.Status.CLAIMED && TEAM_B.equals(loaded.teamId()),
                "loaded claim resolves its stable FTB team ID");
        check(requested.get().dimension().equals(Level.OVERWORLD), "lookup uses the requested world dimension");
        int beforeUnloaded = lookups.get();
        check(FtbTerritoryAdapter.lookup(api, Level.OVERWORLD, CHUNK, false, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.CHUNK_UNLOADED && lookups.get() == beforeUnloaded,
                "unloaded chunk is rejected without calling the manager or loading it");

        check(FtbTerritoryAdapter.lookup(api, Level.NETHER, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.UNCLAIMED,
                "same coordinates in another dimension are a separate lookup");
        current.set(claim(Level.OVERWORLD, CHUNK, TEAM_C, false, false, true, true));
        var changed = FtbTerritoryAdapter.lookup(api, Level.OVERWORLD, CHUNK, true, OWNER_A);
        check(changed.status() == FtbTerritoryAdapter.Status.CLAIMED && TEAM_C.equals(changed.teamId()),
                "territorial owner changes are visible on the next fresh lookup");
        current.set(null);
        check(FtbTerritoryAdapter.lookup(api, Level.OVERWORLD, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.UNCLAIMED,
                "claim removal is visible on the next fresh lookup; no authority cache remains");

        FTBChunksAPI.API unavailable = api(false, pos -> { lookups.incrementAndGet(); return null; });
        int beforeUnavailable = lookups.get();
        check(FtbTerritoryAdapter.lookup(unavailable, Level.OVERWORLD, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.MANAGER_UNAVAILABLE && lookups.get() == beforeUnavailable,
                "unavailable FTB manager fails closed without a chunk query");
        check(FtbTerritoryAdapter.lookup(api(true, pos -> claim(Level.OVERWORLD, new ChunkPos(1, 1), TEAM_B,
                        false, false, true, true)), Level.OVERWORLD, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.INVALID_RECORD,
                "claim records for a different dimension or chunk are rejected");
        check(FtbTerritoryAdapter.lookup(api(true, pos -> claim(Level.OVERWORLD, CHUNK, TEAM_B,
                        false, false, true, true, false)), Level.OVERWORLD, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN,
                "invalid FTB team identity fails closed");
        check(FtbTerritoryAdapter.lookup(api(true, pos -> claimWithoutTeam(Level.OVERWORLD, CHUNK)),
                        Level.OVERWORLD, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN,
                "missing FTB team identity fails closed");
        check(FtbTerritoryAdapter.lookup(null, Level.OVERWORLD, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.MANAGER_UNAVAILABLE,
                "missing public API fails closed");
        check(FtbTerritoryAdapter.lookup(api(true, pos -> null), null, CHUNK, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.INVALID_POSITION,
                "missing dimension fails closed");
        check(FtbTerritoryAdapter.lookup(api(true, pos -> null), Level.OVERWORLD, null, true, OWNER_A).status() ==
                        FtbTerritoryAdapter.Status.INVALID_POSITION,
                "missing chunk position fails closed");
        check(FtbTerritoryAdapter.validatedBlockPos(null, -64, 320) == null &&
                        FtbTerritoryAdapter.validatedBlockPos(new net.minecraft.world.phys.Vec3(Double.NaN, 0, 0), -64, 320) == null &&
                        FtbTerritoryAdapter.validatedBlockPos(new net.minecraft.world.phys.Vec3(0, 320, 0), -64, 320) == null,
                "invalid, non-finite and out-of-build-height physical positions are rejected");

        UUID ownerB = id("20000000-0000-4000-8000-000000000002");
        AtomicInteger pairLookups = new AtomicInteger();
        AtomicReference<ClaimedChunk> pairClaim = new AtomicReference<>(claimForPlayers(
                Level.OVERWORLD, CHUNK, TEAM_A, Set.of(OWNER_A), Set.of(), true, true));
        FTBChunksAPI.API pairApi = api(true, pos -> {
            pairLookups.incrementAndGet();
            return pos.dimension().equals(Level.OVERWORLD) && pos.x() == CHUNK.x && pos.z() == CHUNK.z
                    ? pairClaim.get() : null;
        });
        FtbTerritoryAdapter.lookup(pairApi, Level.OVERWORLD, CHUNK, true, OWNER_A);
        FtbTerritoryAdapter.lookup(pairApi, Level.OVERWORLD, CHUNK, true, ownerB);
        FtbTerritoryAdapter.lookup(pairApi, Level.OVERWORLD, CHUNK, true, OWNER_A);
        check(pairLookups.get() == 3,
                "the prior owner-view plus protection lookup shape requires three manager reads per decision");
        pairLookups.set(0);
        var pair = FtbTerritoryAdapter.lookupPair(pairApi, Level.OVERWORLD, CHUNK, true, OWNER_A, ownerB);
        check(pairLookups.get() == 1 && pair.first().teamMember() && pair.first().ally() &&
                        !pair.second().teamMember() && !pair.second().ally(),
                "one FTB manager read projects accurate owner-specific views for both actors");
        check(FtbTerritoryAdapter.isProtected(pair.first(), OWNER_A, FtbTerritoryAdapter.Action.GENERAL) &&
                        pairLookups.get() == 1,
                "resolved territory protection reuses the operation's FTB claim without another manager read");
        pairClaim.set(claimForPlayers(Level.OVERWORLD, CHUNK, TEAM_C,
                Set.of(ownerB), Set.of(), true, true));
        var nextPair = FtbTerritoryAdapter.lookupPair(pairApi, Level.OVERWORLD, CHUNK, true, OWNER_A, ownerB);
        check(pairLookups.get() == 2 && TEAM_C.equals(nextPair.first().teamId()) &&
                        nextPair.second().teamMember(),
                "a later operation reads updated claim ownership without reusing an earlier operation's snapshot");
    }

    private static void defensiveAuthorization() throws Exception {
        var attacker = snapshot(TEAM_B, Set.of(), Set.of(TEAM_A), Set.of(), false);
        var defender = snapshot(TEAM_A, Set.of(), Set.of(), Set.of(), false);
        Relation global = FtbDiplomacyAdapter.resolveSnapshots(OWNER_A, id("20000000-0000-4000-8000-000000000002"),
                true, false, defender, attacker, Set.of(TEAM_A, TEAM_B));
        check(global == Relation.NEUTRAL,
                "incoming unilateral hostility does not globally change the defender's Relation");

        var home = new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, TEAM_A, null,
                true, true, false, false);
        var intruder = new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, TEAM_A, null,
                false, false, false, false);
        UUID intruderOwner = id("20000000-0000-4000-8000-000000000002");
        check(FtbTerritoryAdapter.defensiveCombatDecision(home, intruder, OWNER_A,
                        intruderOwner, true, true, Relation.ENEMY, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "a team member reported ally=true by FTB can defend against a hostile intruder on their own claim");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(home, intruder, OWNER_A,
                        intruderOwner, true, true, Relation.ENEMY, false,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "revoked or absent incoming hostility revokes defensive authority immediately");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(home, intruder, OWNER_A,
                        intruderOwner, true, false, Relation.ENEMY, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "defensive authority does not extend outside the defender's own effective claim team");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(
                        new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, TEAM_A, null,
                                false, false, true, true), intruder, OWNER_A,
                        intruderOwner, true, true, Relation.ENEMY, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "a third-party or non-member claim is not treated as the defender's home territory");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(home, intruder, OWNER_A,
                        intruderOwner, false, true, Relation.ENEMY, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "unconfirmed Sable ownership cannot receive defensive authority");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(home, intruder, OWNER_A, null, true, true,
                        Relation.ENEMY, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "unknown hostile owner fails closed");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(
                        new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, TEAM_A, null,
                                true, true, true, true),
                        new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, TEAM_A, null,
                                false, true, true, true), OWNER_A,
                        intruderOwner, true, true, Relation.FRIEND, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "native allies remain protected from defensive targeting");
        check(!FtbTerritoryAdapter.defensiveCombatDecision(
                        FtbTerritoryAdapter.Territory.state(FtbTerritoryAdapter.Status.CLAIMED_IDENTITY_UNKNOWN),
                        intruder, OWNER_A, intruderOwner, true, false, Relation.UNKNOWN, true,
                        FtbDiplomacyProperties.TerritorialPolicy.DEFENSIVE),
                "unknown territory owner cannot grant defensive authority");
        check(FtbDiplomacyAdapter.hasDirectedHostility(TEAM_B, TEAM_A, attacker, defender) &&
                        !FtbDiplomacyAdapter.isReciprocalWar(TEAM_B, TEAM_A, attacker, defender),
                "directional incoming hostility is distinct from bilateral war");
        check(FtbTerritoryAdapter.protectsExplosion(claimed(false, false, true, false), false),
                "defensive combat authority never grants structural damage without bilateral war");

        String adapter = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbDiplomacyAdapter.java"));
        String territory = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbTerritoryAdapter.java"));
        String combat = Files.readString(Path.of("src/main/java/local/cmi/core/CombatServices.java"));
        check(!adapter.contains("setProperty(") && !territory.contains("setProperty("),
                "contextual defense reads current diplomacy and creates no persistent declaration");
        check(combat.contains("allowsDefensiveCombat(") && combat.contains("OperationalCore.evaluate") &&
                        !combat.contains("setProperty("),
                "the operational gate reuses contextual defense per current target without persisting diplomacy");
    }

    private static void scopeCleanup() {
        Actor actor = new Actor(OWNER_A, "", null);
        AtomicInteger calls = new AtomicInteger();
        FtbTerritoryExplosionContext.runScoped(null, null, actor, true, () -> {
            check(FtbTerritoryExplosionContext.hasActiveScope(), "explosion scope exists only during wrapped FTB evaluation");
            FtbTerritoryExplosionContext.runScoped(null, null, null, false, calls::incrementAndGet);
            check(FtbTerritoryExplosionContext.hasActiveScope(), "nested unaccredited evaluation restores its parent scope");
        });
        check(calls.get() == 1 && !FtbTerritoryExplosionContext.hasActiveScope(),
                "nested scopes close cleanly after a normal return");
        try {
            FtbTerritoryExplosionContext.runScoped(null, null, actor, true, () -> {
                throw new IllegalStateException("fixture");
            });
            throw new AssertionError("fixture exception did not propagate");
        } catch (IllegalStateException expected) {
            check(!FtbTerritoryExplosionContext.hasActiveScope(),
                    "exceptional FTB evaluation leaves no residual war exception");
        }
    }

    private static void integrations() throws Exception {
        check(CombatServices.independentProtectionBlocks(true, false) &&
                        CombatServices.independentProtectionBlocks(false, true) &&
                        !CombatServices.independentProtectionBlocks(false, false),
                "MineColonies and IFF friend protections remain independent and effective");
        String integration = Files.readString(Path.of("src/main/java/local/cmi/CreateMilitaryIntegration.java"));
        String mixin = Files.readString(Path.of("src/main/java/local/cmi/mixin/safety/FtbChunksWarExplosionMixin.java"));
        String context = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbTerritoryExplosionContext.java"));
        String adapter = Files.readString(Path.of("src/main/java/local/cmi/diplomacy/FtbTerritoryAdapter.java"));
        String sable = Files.readString(Path.of("src/main/java/local/cmi/missiles/RadarSpearStructural.java"));
        check(integration.contains("isProtectedFromExplosionTerrain") && integration.contains("accreditedExplosion"),
                "production filters each managed explosion's entities and blocks through CMI authorization");
        check(mixin.contains("lambda$explosionDetonate$6") && mixin.contains("explosionDetonate(") &&
                        mixin.contains("runFtbExplosion"),
                "the mixin wraps only FTB's exact explosion handler and per-chunk predicate");
        check(context.contains("action.run();") && context.contains("finally") &&
                        context.contains("FtbDiplomacyAdapter.isReciprocalWar"),
                "the original FTB handler always runs; reciprocal war is reevaluated and scope closes in finally");
        check(!mixin.contains("allowExplosions()") && !context.contains("setBypassProtection") &&
                        !adapter.contains("setBypassProtection"),
                "the patch does not replace FTB's global allowExplosions policy or bypass protection");
        check(adapter.contains("data.canExplosionsDamageTerrain()") && adapter.contains("data.allowPVP()"),
                "original FTB permission values remain read-only and distinct");
        check(sable.contains("CombatServices.isProtected(level, actor, first.worldHit())") &&
                        !sable.contains("CombatServices.isProtected(level, actor, Vec3.atCenterOf(first.plotPos()))"),
                "Sable territorial checks use the physical world hit, never PlotGrid coordinates");
        check(!adapter.contains("forceLoad") && !adapter.contains("setClaim") && !adapter.contains("setTeamData"),
                "territory adapter performs read-only lookups and has no claim mutation or forced-load path");
    }

    private static FtbTerritoryAdapter.Territory claimed(boolean member, boolean ally, boolean pvp, boolean explosions) {
        return new FtbTerritoryAdapter.Territory(FtbTerritoryAdapter.Status.CLAIMED, TEAM_B, null,
                member, ally, pvp, explosions);
    }

    private static FtbDiplomacyAdapter.TeamSnapshot snapshot(UUID id, Set<UUID> allies, Set<UUID> hostiles,
                                                              Set<UUID> contradictory, boolean nativeAlly) {
        return new FtbDiplomacyAdapter.TeamSnapshot(id, true, allies, hostiles, contradictory, nativeAlly);
    }

    static FTBChunksAPI.API api(boolean loaded, Function<ChunkDimPos, ClaimedChunk> lookup) {
        ClaimedChunkManager manager = proxy(ClaimedChunkManager.class, (method, args) ->
                method.getName().equals("getChunk") ? lookup.apply((ChunkDimPos) args[0]) : defaultValue(method.getReturnType()));
        return proxy(FTBChunksAPI.API.class, (method, args) -> switch (method.getName()) {
            case "isManagerLoaded" -> loaded;
            case "getManager" -> loaded ? manager : null;
            default -> defaultValue(method.getReturnType());
        });
    }

    private static ClaimedChunk claim(ResourceKey<Level> dimension, ChunkPos pos, UUID teamId,
                                      boolean member, boolean ally, boolean pvp, boolean explosions) {
        return claim(dimension, pos, teamId, member, ally, pvp, explosions, true, null);
    }

    private static ClaimedChunk claim(ResourceKey<Level> dimension, ChunkPos pos, UUID teamId,
                                      boolean member, boolean ally, boolean pvp, boolean explosions,
                                      boolean validTeam) {
        return claim(dimension, pos, teamId, member, ally, pvp, explosions, validTeam, null);
    }

    private static ClaimedChunk claim(ResourceKey<Level> dimension, ChunkPos pos, UUID teamId,
                                      boolean member, boolean ally, boolean pvp, boolean explosions,
                                      boolean validTeam, Team overrideTeam) {
        ChunkDimPos dimPos = new ChunkDimPos(dimension, pos);
        Team team = overrideTeam == null ? proxy(Team.class, (method, args) -> switch (method.getName()) {
            case "getId" -> teamId;
            case "isValid" -> validTeam;
            default -> defaultValue(method.getReturnType());
        }) : overrideTeam;
        ChunkTeamData teamData = proxy(ChunkTeamData.class, (method, args) -> switch (method.getName()) {
            case "getTeam" -> team;
            case "isTeamMember" -> member;
            case "isAlly" -> ally;
            case "allowPVP" -> pvp;
            case "canExplosionsDamageTerrain" -> explosions;
            default -> defaultValue(method.getReturnType());
        });
        return proxy(ClaimedChunk.class, (method, args) -> switch (method.getName()) {
            case "getPos" -> dimPos;
            case "getTeamData" -> teamData;
            default -> defaultValue(method.getReturnType());
        });
    }

    /** API proxy whose membership flags are evaluated per queried player UUID, like FTB's public API. */
    static ClaimedChunk claimForPlayers(ResourceKey<Level> dimension, ChunkPos pos, UUID teamId,
                                        Set<UUID> members, Set<UUID> allies,
                                        boolean pvp, boolean explosions) {
        ChunkDimPos dimPos = new ChunkDimPos(dimension, pos);
        Team team = proxy(Team.class, (method, args) -> switch (method.getName()) {
            case "getId" -> teamId;
            case "isValid" -> true;
            default -> defaultValue(method.getReturnType());
        });
        ChunkTeamData data = proxy(ChunkTeamData.class, (method, args) -> switch (method.getName()) {
            case "getTeam" -> team;
            case "isTeamMember" -> args.length > 0 && members.contains(args[0]);
            // FTB Chunks' implementation treats team members as allies for claim checks.
            case "isAlly" -> args.length > 0 && (members.contains(args[0]) || allies.contains(args[0]));
            case "allowPVP" -> pvp;
            case "canExplosionsDamageTerrain" -> explosions;
            default -> defaultValue(method.getReturnType());
        });
        return proxy(ClaimedChunk.class, (method, args) -> switch (method.getName()) {
            case "getPos" -> dimPos;
            case "getTeamData" -> data;
            default -> defaultValue(method.getReturnType());
        });
    }

    private static ClaimedChunk claimWithoutTeam(ResourceKey<Level> dimension, ChunkPos pos) {
        ChunkDimPos dimPos = new ChunkDimPos(dimension, pos);
        ChunkTeamData data = proxy(ChunkTeamData.class, (method, args) -> switch (method.getName()) {
            case "getTeam" -> null;
            case "isTeamMember", "isAlly", "allowPVP", "canExplosionsDamageTerrain" -> false;
            default -> defaultValue(method.getReturnType());
        });
        return proxy(ClaimedChunk.class, (method, args) -> switch (method.getName()) {
            case "getPos" -> dimPos;
            case "getTeamData" -> data;
            default -> defaultValue(method.getReturnType());
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Invocation invocation) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (self, method, args) -> {
            if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                case "toString" -> type.getSimpleName() + "Fixture";
                case "hashCode" -> System.identityHashCode(self);
                case "equals" -> self == args[0];
                default -> null;
            };
            return invocation.invoke(method, args == null ? new Object[0] : args);
        });
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        return null;
    }

    @FunctionalInterface private interface Invocation {
        Object invoke(java.lang.reflect.Method method, Object[] args) throws Throwable;
    }

    private static UUID id(String value) { return UUID.fromString(value); }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
