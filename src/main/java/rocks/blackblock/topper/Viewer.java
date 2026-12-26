package rocks.blackblock.topper;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import rocks.blackblock.basalt.api.test.WorldTests;
import rocks.blackblock.basalt.gametest.GameTests;
import rocks.blackblock.basalt.gui.screen.ScreenMenu;

/** A player of a world test who looks at a screen: what they click, what they carry and what their client is sent. */
record Viewer(GameTestHelper helper, ServerPlayer player, EmbeddedChannel channel) {

    /** The first slot of the player's own inventory on a screen, and of the hotbar. */
    static final int INVENTORY = 54, HOTBAR = 81;

    static Viewer join(GameTestHelper helper, GameType mode) {
        var joined = GameTests.joinMock(helper.getLevel(), new GameProfile(UUID.randomUUID(), "viewer"),
            (level, cookie) -> new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation()));
        joined.player().setGameMode(mode);
        joined.player().getInventory().clearContent();
        joined.player().snapTo(helper.absoluteVec(new Vec3(3.5, 2, 1.5)));
        return new Viewer(helper, joined.player(), joined.channel());
    }

    /** Runs a test with a player of this mode who has the right to the creative screen while it lasts. */
    static void asStaff(GameTestHelper helper, GameType mode, Consumer<Viewer> test) {
        Viewer viewer = join(helper, mode);
        PlayerList players = helper.getLevel().getServer().getPlayerList();
        WorldTests.finish(helper, WorldTests.withGlobalState(helper, () -> {
            viewer.op();
            return null;
        }, none -> WorldTests.owner(helper, () -> {
            test.accept(viewer);
            return null;
        }), none -> players.deop(viewer.player.nameAndId())));
    }

    /** Gives the right, on the global tick. */
    void op() {
        player.level().getServer().getPlayerList().op(player.nameAndId(), Optional.of(LevelBasedPermissionSet.forLevel(CreativeScreen.WITHOUT_PROVIDER)), Optional.empty());
    }

    ScreenMenu menu() {
        if (player.containerMenu instanceof ScreenMenu menu) return menu;
        throw helper.assertionException("no screen is open but " + player.containerMenu);
    }

    ItemStack carried() {
        return player.containerMenu.getCarried();
    }

    /** One click or key as the client reports it, {@code button} being the mouse button or the number key. */
    void click(int slot, int button, ContainerInput input) {
        menu().clicked(slot, button, input, player);
    }

    void click(int slot) {
        click(slot, 0, ContainerInput.PICKUP);
    }

    /** A click that comes from the client as a packet, made on the screen as it was when its state had this number. */
    void send(int slot, int button, ContainerInput input, int stateId) {
        player.connection.handleContainerClick(new ServerboundContainerClickPacket(player.containerMenu.containerId, stateId, (short) slot, (byte) button, input,
            Int2ObjectMaps.emptyMap(), HashedStack.EMPTY));
    }

    /** The items the slots of the list show, in their order. */
    List<Item> shown(IntStream slots) {
        return slots.mapToObj(slot -> menu().getSlot(slot).getItem()).filter(stack -> !stack.isEmpty()).map(ItemStack::getItem).toList();
    }

    /** What the screen says a button does. */
    String title(int slot) {
        return menu().getSlot(slot).getItem().getHoverName().getString();
    }

    /** The chat lines the client was sent since they were last asked for. */
    List<String> told() {
        return GameTests.drain(channel).stream().filter(ClientboundSystemChatPacket.class::isInstance).map(ClientboundSystemChatPacket.class::cast)
            .filter(packet -> !packet.overlay()).map(ClientboundSystemChatPacket::content).map(Component::getString).toList();
    }

    void assertCarries(ItemStack wanted, String when) {
        helper.assertTrue(ItemStack.matches(carried(), wanted), "the hand holds " + carried() + " with " + carried().getComponentsPatch() + " and not " + wanted + " " + when);
    }

    void assertPockets(int count, String when) {
        int held = 0;
        for (ItemStack stack : player.getInventory()) held += stack.getCount();
        helper.assertValueEqual(held, count, "items in the inventory " + when);
    }
}
