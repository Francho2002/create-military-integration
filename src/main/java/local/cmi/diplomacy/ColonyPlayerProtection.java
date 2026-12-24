package local.cmi.diplomacy;

import local.cmi.core.Relation;
import local.cmi.diplomacy.FtbDiplomacyProperties.TerritorialPolicy;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

/** Applies CMI's colony PvP policy to direct and player-attributed damage while preserving native vetoes. */
public final class ColonyPlayerProtection {
    private ColonyPlayerProtection() {}

    static boolean hostilePair(FtbDiplomacyAdapter.PairAssessment pair) {
        return pair != null && pair.available() && !pair.contradictory() && !pair.sameEffectiveTeam() &&
                pair.observerRelation() == Relation.ENEMY && pair.observerDirectedHostility() &&
                pair.observerTeamId() != null && pair.targetTeamId() != null &&
                !pair.observerTeamId().equals(pair.targetTeamId());
    }

    static boolean territoryMatches(FtbDiplomacyAdapter.PairAssessment pair, MineColoniesTerritory.Colony colony,
                                    FtbTerritoryAdapter.Territory ftb) {
        return hostilePair(pair) && colony != null && colony.ownerTeam() != null && ftb != null &&
                colony.ownerTeam().equals(pair.targetTeamId()) &&
                MineColoniesTerritory.compatibleOverlap(ftb.status(), ftb.teamId(), colony.ownerTeam()) &&
                (ftb.status() == FtbTerritoryAdapter.Status.UNCLAIMED || ftb.allowPvp());
    }

    /** Directional territorial defense is limited to a hostile intruder inside the defender's colony. */
    static boolean defensiveColonyCombat(FtbDiplomacyAdapter.PairAssessment pair,
                                         MineColoniesTerritory.Colony colony,
                                         FtbTerritoryAdapter.Territory ftb,
                                         TerritorialPolicy policy) {
        return pair != null && pair.available() && !pair.contradictory() && !pair.sameEffectiveTeam() &&
                pair.observerTeamId() != null && pair.targetTeamId() != null &&
                pair.targetRelation() == Relation.ENEMY && pair.targetDirectedHostility() &&
                colony != null && colony.ownerTeam() != null &&
                colony.ownerTeam().equals(pair.observerTeamId()) &&
                !colony.ownerTeam().equals(pair.targetTeamId()) &&
                policy == TerritorialPolicy.DEFENSIVE && ftb != null &&
                MineColoniesTerritory.compatibleOverlap(ftb.status(), ftb.teamId(), colony.ownerTeam()) &&
                (ftb.status() == FtbTerritoryAdapter.Status.UNCLAIMED || ftb.teamMember() && ftb.allowPvp());
    }

    private static boolean permits(ServerLevel level, ServerPlayer attacker, ServerPlayer victim) {
        if (level.getServer() == null || !level.getServer().isSameThread() ||
                attacker.serverLevel() != level || victim.serverLevel() != level ||
                level.getServer().getPlayerList().getPlayer(attacker.getUUID()) != attacker ||
                level.getServer().getPlayerList().getPlayer(victim.getUUID()) != victim) return false;
        var from = MineColoniesTerritory.placementScope(level, attacker.blockPosition());
        var to = MineColoniesTerritory.placementScope(level, victim.blockPosition());
        if (from == MineColoniesTerritory.PlacementScope.OUTSIDE && to == MineColoniesTerritory.PlacementScope.OUTSIDE)
            return true;
        if (from == MineColoniesTerritory.PlacementScope.UNKNOWN || to == MineColoniesTerritory.PlacementScope.UNKNOWN)
            return false;
        try {
            var pair = FtbDiplomacyAdapter.assessPair(attacker.getUUID(), victim.getUUID());
            boolean directedAttack = hostilePair(pair);
            // Preserve the native permission at the attacker's location.
            MineColoniesTerritory.Colony origin = null;
            if (from == MineColoniesTerritory.PlacementScope.CLAIMED) {
                origin = MineColoniesTerritory.inspect(level, attacker.blockPosition()).colony();
                if (origin == null || origin.ownerTeam() == null || !MineColoniesTerritory.allowsNativeEdit(
                        level, attacker.blockPosition(), attacker, com.minecolonies.api.colony.permissions.Action.ATTACK_ENTITY))
                    return false;
                // The native pvp_mode/raid exception remains independent and is never granted here.
                var originPair = FtbDiplomacyAdapter.assessPair(attacker.getUUID(), origin.owner());
                if (originPair == null || !originPair.available() || originPair.contradictory()) return false;
            }
            var ftb = FtbTerritoryAdapter.resolve(level, victim.blockPosition(), attacker.getUUID());
            MineColoniesTerritory.Colony targetColony = null;
            boolean defensive = false;
            boolean targetTerritoryAllowed = to == MineColoniesTerritory.PlacementScope.OUTSIDE;
            if (to == MineColoniesTerritory.PlacementScope.CLAIMED) {
                targetColony = MineColoniesTerritory.inspect(level, victim.blockPosition()).colony();
                if (from == MineColoniesTerritory.PlacementScope.CLAIMED &&
                        MineColoniesTerritory.sameIdentity(origin, targetColony)) {
                    defensive = defensiveColonyCombat(pair, targetColony, ftb,
                            FtbDiplomacyAdapter.territorialPolicy(targetColony.ownerTeam()));
                }
                if (directedAttack) {
                    var colonyPair = targetColony == null ? null :
                            FtbDiplomacyAdapter.assessPair(attacker.getUUID(), targetColony.owner());
                    targetTerritoryAllowed = territoryMatches(colonyPair, targetColony, ftb);
                }
            }
            if (!directedAttack && !defensive) return false;
            if (!targetTerritoryAllowed && !defensive) return false;
            if (!defensive && FtbTerritoryAdapter.isProtected(ftb, attacker.getUUID(), FtbTerritoryAdapter.Action.PVP))
                return false;
            return true;
        } catch (RuntimeException | LinkageError unavailable) { return false; }
    }

    public static void onAttack(AttackEntityEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer attacker) ||
                !(event.getTarget() instanceof ServerPlayer victim) || attacker.serverLevel() != victim.serverLevel()) return;
        if (!permits(attacker.serverLevel(), attacker, victim)) event.setCanceled(true);
    }

    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer victim) ||
                !(event.getSource().getEntity() instanceof ServerPlayer attacker) ||
                attacker == victim ||
                attacker.serverLevel() != victim.serverLevel()) return;
        if (!permits(victim.serverLevel(), attacker, victim)) event.setCanceled(true);
    }
}
