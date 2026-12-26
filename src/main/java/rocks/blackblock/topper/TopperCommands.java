package rocks.blackblock.topper;

import com.mojang.brigadier.Command;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import rocks.blackblock.basalt.api.schedule.Owners;
import rocks.blackblock.basalt.command.CommandTargets;
import rocks.blackblock.basalt.util.command.CommandCreator;

/** The command that opens the screen. */
final class TopperCommands {

    private TopperCommands() {}

    static void register() {
        CommandCreator.getRoot("blackblock").getChild("creative").requires(CreativeScreen.PERMISSION, CreativeScreen.WITHOUT_PROVIDER).onExecute(opens(CreativeScreen::new));
    }

    /** Opens a screen of the player's own things, on the thread that ticks them. */
    private static Command<CommandSourceStack> opens(Function<ServerPlayer, MenuProvider> screen) {
        return context -> CommandTargets.await(Owners.<ServerPlayer, CommandTargets.Result>onEntity(context.getSource().getPlayerOrException(), player -> {
            boolean opened = player.openMenu(screen.apply(player)).isPresent();
            return () -> opened ? 1 : 0;
        }));
    }
}
