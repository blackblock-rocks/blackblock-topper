package rocks.blackblock.topper;

import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;
import rocks.blackblock.basalt.gui.input.Pageable;
import rocks.blackblock.basalt.gui.screen.ScreenDefinition;
import rocks.blackblock.basalt.gui.screen.ScreenMenu;
import rocks.blackblock.basalt.gui.screen.ScreenProvider;
import rocks.blackblock.basalt.gui.screen.WidgetValues;
import rocks.blackblock.basalt.gui.slot.ButtonSlot;
import rocks.blackblock.basalt.gui.slot.ButtonSlot.BackgroundType;
import rocks.blackblock.basalt.gui.texture.GuiIcons;
import rocks.blackblock.basalt.gui.texture.IconTexture;
import rocks.blackblock.basalt.gui.texture.ScreenTexture;
import rocks.blackblock.basalt.gui.widget.PagerWidget;
import rocks.blackblock.basalt.gui.widget.Widget;

/**
 * A list a player leafs through and sorts. It is made anew at each click that changes it, on the thread of its player, and does
 * nothing while it is only looked at.
 *
 * @param <T> what is listed
 */
abstract class BrowseScreen<T> extends ScreenProvider implements Pageable<T>, WidgetValues {

    private static final int PAGER = 50;

    protected final ServerPlayer player;
    private final String name;
    private final ScreenTexture background;
    private int page = 1;
    protected SortBy sort = SortBy.DEFAULT;
    /** Whether the list is shown from its other end. */
    private boolean reversed;
    private List<T> listed = List.of();

    /** @param name what advancements know the screen by */
    BrowseScreen(ServerPlayer player, String name, ScreenTexture background) {
        this.player = player;
        this.name = name;
        this.background = background;
    }

    /** The background of such a screen, which lies over the chest screen and shows which of these slots is under the mouse. */
    static ScreenTexture background(String path, int... slots) {
        return new ScreenTexture(Identifier.fromNamespaceAndPath(BlackblockTopper.NAMESPACE, "gui/" + path), 0, 0).highlight(slots);
    }

    /** Draws a background once, so that the resource pack holds it. */
    static void prepare(String name, ScreenTexture background) {
        ScreenDefinition screen = new ScreenDefinition(name);
        screen.setBackground(background.with(screen));
        screen.prepare();
    }

    /** Everything there is to list, sorted as asked with the most or the first in front. */
    protected abstract List<T> list();

    /** What this list can be sorted by. */
    protected abstract List<SortBy> sorts();

    /** Puts the tabs and other buttons of the screen in their places. */
    protected abstract void decorate(ScreenDefinition screen);

    /** Shows one thing of the page. */
    protected abstract void show(ScreenDefinition screen, int index, T thing);

    @Override
    public final ScreenDefinition getScreen() {
        ScreenDefinition screen = new ScreenDefinition(name);
        screen.setCloneSlots(false);
        screen.setBackground(background.with(screen));
        decorate(screen);
        listed = reversed ? list().reversed() : list();
        setPage(page);
        addPagerWidget(screen, PAGER);
        forEachItemOnCurrentPage((thing, index, count) -> show(screen, index, thing));
        return screen;
    }

    @Override
    public final List<T> getPageableItems() {
        return listed;
    }

    @Override
    public final void setPageValue(int page) {
        this.page = page;
    }

    @Override
    public final int getPageValue() {
        return page;
    }

    @Override
    @SuppressWarnings("unchecked")
    public final <V> V getWidgetValue(Widget<V> widget) {
        return widget instanceof PagerWidget ? (V) (Integer) page : null;
    }

    /** Shows the list anew from its first page. */
    private void again(ScreenMenu menu) {
        page = 1;
        menu.replaceScreen(this);
    }

    /** A button that changes the list, the right mouse button going the other way. */
    protected final ButtonSlot button(ScreenDefinition screen, int slot, BackgroundType type, String title, @Nullable IconTexture icon, IntConsumer change) {
        ButtonSlot button = screen.addButton(slot);
        button.setTitle(title);
        button.setBackgroundType(type);
        if (icon != null) button.addOverlay(icon);
        button.addAllClicksListener((menu, clicked) -> {
            change.accept(1);
            again(menu);
        });
        button.addRightClickListener((menu, clicked) -> {
            change.accept(-1);
            again(menu);
        });
        return button;
    }

    /** What the list is sorted by, and beside it which end of it comes first. */
    protected final void addSorting(ScreenDefinition screen, int slot) {
        ButtonSlot by = button(screen, slot, BackgroundType.SMALL, sort.title, GuiIcons.SORT, step -> sort = sort.next(sorts(), step));
        if (sort.icon != null) by.addOverlay(sort.icon);
        boolean ascending = sort.ascends() != reversed;
        button(screen, slot + 1, BackgroundType.SMALL, ascending ? "Ascending" : "Descending", ascending ? GuiIcons.SORT_ASCENDING : GuiIcons.SORT_DESCENDING,
            step -> reversed = !reversed);
    }
}
