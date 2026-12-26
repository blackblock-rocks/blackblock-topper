package rocks.blackblock.topper;

import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import rocks.blackblock.basalt.api.permission.Permissions;
import rocks.blackblock.basalt.gui.screen.ScreenDefinition;
import rocks.blackblock.basalt.gui.screen.ScreenMenu;
import rocks.blackblock.basalt.gui.slot.ButtonSlot;
import rocks.blackblock.basalt.gui.slot.ButtonSlot.BackgroundType;
import rocks.blackblock.basalt.gui.slot.MouseButton;
import rocks.blackblock.basalt.gui.texture.GuiIcons;
import rocks.blackblock.basalt.gui.texture.IconTexture;
import rocks.blackblock.basalt.gui.texture.ScreenTexture;
import rocks.blackblock.basalt.kept.MissingContent;

/** The items of all modules in sections, for players in creative mode with the right to take them; anybody else only looks. */
final class CreativeScreen extends BrowseScreen<Catalogue.Entry> {

    static final String PERMISSION = "blackblock.command.creative";
    static final PermissionLevel WITHOUT_PROVIDER = PermissionLevel.GAMEMASTERS;
    static final int PAGE = 36;
    static final int FIRST_ITEM = 9;
    static final int SORT = 45;
    /** The tab that shows everything stands apart from those of the sections. */
    static final int ALL_TAB = 8;

    private static final String NAME = "creative_input";
    private static final ScreenTexture BACKGROUND = background("bb_creative", IntStream.range(FIRST_ITEM, FIRST_ITEM + PAGE).toArray());

    /** The section that is shown, or null for all of them. */
    private @Nullable Section section;

    CreativeScreen(ServerPlayer player) {
        super(player, NAME, BACKGROUND);
        setDisplayName("Blackblock Creative");
    }

    static void prepareAssets() {
        prepare(NAME, BACKGROUND);
    }

    @Override
    public int getMaxItemsPerPage() {
        return PAGE;
    }

    @Override
    protected List<Catalogue.Entry> list() {
        return sort.sorted(Catalogue.current().items(section), player.getStats());
    }

    @Override
    protected List<SortBy> sorts() {
        return SortBy.ITEMS;
    }

    @Override
    protected void decorate(ScreenDefinition screen) {
        for (Section each : Section.values()) tab(screen, each.ordinal(), each, each.title, each.icon);
        tab(screen, ALL_TAB, null, "All", GuiIcons.ASTERISK);
        addSorting(screen, SORT);
    }

    private void tab(ScreenDefinition screen, int slot, @Nullable Section shown, String title, IconTexture icon) {
        button(screen, slot, section == shown ? BackgroundType.TOP_TAB_SELECTED : BackgroundType.TOP_TAB_UNSELECTED, title, icon, step -> section = shown);
    }

    @Override
    protected void show(ScreenDefinition screen, int index, Catalogue.Entry entry) {
        ButtonSlot button = screen.addButton(FIRST_ITEM + index);
        button.set(new ItemStack(entry.item()));
        button.addLeftClickListener((menu, slot) -> click(menu, entry.item(), MouseButton.LEFT));
        button.addRightClickListener((menu, slot) -> click(menu, entry.item(), MouseButton.RIGHT));
        button.addMiddleClickListener((menu, slot) -> click(menu, entry.item(), MouseButton.MIDDLE));
    }

    /** Whether the player may take items now, which each click asks anew: the mode or the right may have ended since the last. */
    private boolean mayTake(ScreenMenu menu) {
        if (!Permissions.has(player, PERMISSION, WITHOUT_PROVIDER)) {
            menu.close();
            return false;
        }
        if (player.gameMode.isCreative()) return true;
        menu.showError("Only for creative mode");
        return false;
    }

    /** As in Minecraft's own creative menu: an empty hand takes the item, and a full one is emptied on it. */
    private void click(ScreenMenu menu, Item item, MouseButton button) {
        // The rest of a click on the list before this one would take, or throw away, something nobody pointed at.
        if (menu.clickPredatesScreen() || !mayTake(menu)) return;
        ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) {
            // Made from the item alone, never from a stack that anybody has or that is only shown.
            ItemStack taken = new ItemStack(item);
            if (button == MouseButton.MIDDLE || menu.isPressingShift()) taken.setCount(taken.getMaxStackSize());
            menu.setCarried(taken);
            return;
        }
        // Of a stand-in there is only the one, for a player in creative mode as well.
        if (button == MouseButton.MIDDLE || MissingContent.in(carried)) return;
        if (button == MouseButton.LEFT) menu.setCarried(ItemStack.EMPTY);
        else carried.shrink(1);
    }
}
