package local.cmi.diplomacy;

import dev.ftb.mods.ftbchunks.FTBChunksExpected;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import local.cmi.core.CombatServices;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.fml.ModList;

/** Applies the same FTB Chunks break policy used by its native block-break handler. */
public final class CuttersBlockEditProtection {
    private CuttersBlockEditProtection() {}

    public static boolean allows(UseOnContext context) {
        if (context == null) return false;
        var contextLevel = context.getLevel();
        if (contextLevel.isClientSide()) return true;
        if (!(contextLevel instanceof ServerLevel level)) return false;
        ServerPlayer player = context.getPlayer() instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        BlockPos position = context.getClickedPos();
        try {
            boolean serverThread = level.getServer() != null && level.getServer().isSameThread();
            boolean authenticated = serverThread && player != null && !player.isRemoved() && player.isAlive() &&
                    !player.isSpectator() && player.serverLevel() == level &&
                    level.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
            boolean exactHand = authenticated && context.getHand() != null &&
                    player.getItemInHand(context.getHand()) == context.getItemInHand();
            boolean physicalPosition = position != null &&
                    position.getY() >= level.getMinBuildHeight() && position.getY() < level.getMaxBuildHeight() &&
                    level.getWorldBorder().isWithinBounds(position);
            boolean chunkLoaded = physicalPosition && level.hasChunkAt(position);
            boolean sableSublevel = chunkLoaded && CombatServices.sableSubLevelAt(level, position) != null;
            var api = FTBChunksAPI.api();
            boolean managerLoaded = api.isManagerLoaded();
            boolean ftbDenied = !managerLoaded || !authenticated || !exactHand || !chunkLoaded || sableSublevel ||
                    api.getManager().shouldPreventInteraction(player, context.getHand(), position,
                            FTBChunksExpected.getBlockBreakProtection(), null);
            boolean colonyProtected = chunkLoaded && !sableSublevel && mineColoniesProtects(level, position);
            return allowsByPolicy(serverThread, authenticated, exactHand, physicalPosition, chunkLoaded,
                    sableSublevel, managerLoaded, ftbDenied, colonyProtected);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static boolean allowsByPolicy(boolean serverThread, boolean authenticatedPlayer, boolean exactHand,
            boolean physicalPositionValid, boolean chunkLoaded, boolean sableSublevel, boolean ftbManagerLoaded,
            boolean ftbBreakDenied, boolean mineColoniesProtected) {
        return serverThread && authenticatedPlayer && exactHand && physicalPositionValid && chunkLoaded &&
                !sableSublevel && ftbManagerLoaded && !ftbBreakDenied && !mineColoniesProtected;
    }

    private static boolean mineColoniesProtects(ServerLevel level, BlockPos position) {
        return ModList.get().isLoaded("minecolonies") &&
                com.minecolonies.api.colony.IColonyManager.getInstance()
                        .isCoordinateInAnyColony(level, position);
    }
}
