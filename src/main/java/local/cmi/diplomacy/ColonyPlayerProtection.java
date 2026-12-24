package local.cmi.diplomacy;

import local.cmi.core.Relation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

/** Adds a player-only veto in colony territory. Native PvP and other protection still apply. */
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
            if (!hostilePair(pair)) return false;
            // Preserve the native permission at the attacker's location.
            if (from == MineColoniesTerritory.PlacementScope.CLAIMED) {
                var origin = MineColoniesTerritory.inspect(level, attacker.blockPosition()).colony();
                if (origin == null || origin.ownerTeam() == null || !MineColoniesTerritory.allowsNativeEdit(
                        level, attacker.blockPosition(), attacker, com.minecolonies.api.colony.permissions.Action.ATTACK_ENTITY))
                    return false;
                // The native pvp_mode/raid exception remains independent and is never granted here.
                var originPair = FtbDiplomacyAdapter.assessPair(attacker.getUUID(), origin.owner());
                if (originPair == null || !originPair.available() || originPair.contradictory()) return false;
            }
            var ftb = FtbTerritoryAdapter.resolve(level, victim.blockPosition(), attacker.getUUID());
            if (FtbTerritoryAdapter.isProtected(ftb, attacker.getUUID(), FtbTerritoryAdapter.Action.PVP)) return false;
            if (to == MineColoniesTerritory.PlacementScope.CLAIMED) {
                var colony = MineColoniesTerritory.inspect(level, victim.blockPosition()).colony();
                var colonyPair = colony == null ? null : FtbDiplomacyAdapter.assessPair(attacker.getUUID(), colony.owner());
                if (!territoryMatches(colonyPair, colony, ftb)) return false;
            }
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
                event.getSource().getDirectEntity() != attacker || attacker == victim ||
                attacker.serverLevel() != victim.serverLevel()) return;
        if (!permits(victim.serverLevel(), attacker, victim)) event.setCanceled(true);
    }
}
