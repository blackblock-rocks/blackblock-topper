package rocks.blackblock.topper;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import rocks.blackblock.basalt.gui.screen.ScreenDefinition;
import rocks.blackblock.basalt.gui.slot.ButtonSlot;
import rocks.blackblock.basalt.gui.slot.ButtonSlot.BackgroundType;
import rocks.blackblock.basalt.gui.texture.GuiIcons;
import rocks.blackblock.basalt.gui.texture.IconTexture;
import rocks.blackblock.basalt.gui.texture.ScreenTexture;

/** What a player did with the things of the modules: the statistics the modules count, and what Minecraft counts of each item. */
final class StatisticsScreen extends BrowseScreen<Catalogue.Shown> {

    static final int PAGE = 40;
    static final int GENERAL_TAB = 0, ITEMS_TAB = 9, HIDE = 27, SORT = 46;

    /** The tabs take the first column, so that a row shows eight things. */
    private static final int COLUMNS = 8;
    private static final String NAME = "statistics_input";
    private static final ScreenTexture BACKGROUND = background("bb_stats", IntStream.range(0, PAGE).map(StatisticsScreen::slot).toArray());

    private boolean ofItems;
    private boolean hidesEmpty;

    StatisticsScreen(ServerPlayer player) {
        super(player, NAME, BACKGROUND);
        setDisplayName("Blackblock Statistics");
    }

    static void prepareAssets() {
        prepare(NAME, BACKGROUND);
    }

    /** The slot of the thing with this index on the page. */
    static int slot(int index) {
        return 1 + index + index / COLUMNS;
    }

    @Override
    public int getMaxItemsPerPage() {
        return PAGE;
    }

    @Override
    protected List<Catalogue.Shown> list() {
        ServerStatsCounter stats = player.getStats();
        if (!ofItems) return List.copyOf(Catalogue.current().statistics().stream().filter(statistic -> !hidesEmpty || stats.getValue(statistic.stat()) != 0).toList());
        List<Catalogue.Entry> items = Catalogue.current().items(null);
        if (hidesEmpty) items = items.stream().filter(entry -> SortBy.COUNTS.stream().anyMatch(count -> count.count(stats, entry.item()) != 0)).toList();
        return List.copyOf(sort.sorted(items, stats));
    }

    @Override
    protected List<SortBy> sorts() {
        return ofItems ? SortBy.ITEMS : SortBy.STATISTICS;
    }

    @Override
    protected void decorate(ScreenDefinition screen) {
        tab(screen, GENERAL_TAB, false, "General Stats", GuiIcons.HEART);
        tab(screen, ITEMS_TAB, true, "Items", GuiIcons.INGOT);
        button(screen, HIDE, BackgroundType.SMALL, "Hide Empty Stats", hidesEmpty ? GuiIcons.CHECK : null, step -> hidesEmpty = !hidesEmpty);
        addSorting(screen, SORT);
    }

    private void tab(ScreenDefinition screen, int slot, boolean items, String title, IconTexture icon) {
        button(screen, slot, ofItems == items ? BackgroundType.LEFT_TAB_SELECTED : BackgroundType.LEFT_TAB_UNSELECTED, title, icon, step -> {
            ofItems = items;
            if (!sorts().contains(sort)) sort = SortBy.DEFAULT;
        });
    }

    @Override
    protected void show(ScreenDefinition screen, int index, Catalogue.Shown thing) {
        switch (thing) {
            case Catalogue.Statistic statistic -> say(show(screen, index, statistic.icon(), value(statistic)), () -> Stream.of(value(statistic)));
            case Catalogue.Entry(Item item, int _, String _) -> {
                ButtonSlot button = show(screen, index, item, name(item));
                button.setLore(counts(item).toList());
                say(button, () -> Stream.concat(Stream.of(name(item).append(white(" has the following statistics:"))), counts(item)));
            }
        }
    }

    private static ButtonSlot show(ScreenDefinition screen, int index, Item item, Component title) {
        ButtonSlot button = screen.addButton(slot(index));
        button.set(new ItemStack(item));
        button.setTitle(title);
        return button;
    }

    /** Has a click tell the player in chat what the slot shows, as it is by then. */
    private void say(ButtonSlot button, Supplier<Stream<Component>> lines) {
        button.addAllClicksListener((menu, slot) -> {
            if (!menu.clickPredatesScreen()) lines.get().forEach(player::sendSystemMessage);
        });
    }

    private Component value(Catalogue.Statistic statistic) {
        return yellow(Component.translatable(statistic.key())).append(white(": " + statistic.stat().format(player.getStats().getValue(statistic.stat()))));
    }

    private Stream<Component> counts(Item item) {
        return SortBy.COUNTS.stream().map(count -> yellow(Component.literal("- ")).append(white(count.title + ": " + count.count(player.getStats(), item))));
    }

    private static MutableComponent name(Item item) {
        return yellow(Component.translatable(item.getDescriptionId()));
    }

    private static MutableComponent yellow(MutableComponent text) {
        return text.setStyle(Style.EMPTY.withItalic(false).withColor(ChatFormatting.YELLOW));
    }

    private static Component white(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }
}
