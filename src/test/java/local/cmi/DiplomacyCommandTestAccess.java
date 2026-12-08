package local.cmi;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;

/** Builds the same command tree registered by the production NeoForge event handler. */
public final class DiplomacyCommandTestAccess {
    private DiplomacyCommandTestAccess() {}

    public static CommandDispatcher<CommandSourceStack> registeredCommands() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        CreateMilitaryIntegration.registerCommands(dispatcher);
        return dispatcher;
    }
}
