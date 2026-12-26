package rocks.blackblock.topper;

import com.mojang.brigadier.Command;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import rocks.blackblock.basalt.api.schedule.Owners;
import rocks.blackblock.basalt.command.CommandOwnership;
import rocks.blackblock.basalt.command.CommandTargets;
import rocks.blackblock.basalt.util.command.CommandCreator;
import rocks.blackblock.basalt.util.command.CommandLeaf;

/** The commands that open the screens. */
final class TopperCommands {

    private TopperCommands() {}

    static void register() {
        CommandCreator.getRoot("blackblock").getChild("creative").requires(CreativeScreen.PERMISSION, CreativeScreen.WITHOUT_PROVIDER).onExecute(opens(CreativeScreen::new));
        CommandLeaf statistics = CommandCreator.getRoot("bbstats").ownership(CommandOwnership.OWNER_OF_SOURCE).requires(source -> source.getEntity() instanceof ServerPlayer);
        statistics.onExecute(opens(StatisticsScreen::new));
        statistics.getChild("gui").onExecute(opens(StatisticsScreen::new));
    }

    /** Opens a screen of the player's own things, on the thread that ticks them. */
    private static Command<CommandSourceStack> opens(Function<ServerPlayer, MenuProvider> screen) {
        return context -> CommandTargets.await(Owners.<ServerPlayer, CommandTargets.Result>onEntity(context.getSource().getPlayerOrException(), player -> {
            boolean opened = player.openMenu(screen.apply(player)).isPresent();
            return () -> opened ? 1 : 0;
        }));
    }
}
