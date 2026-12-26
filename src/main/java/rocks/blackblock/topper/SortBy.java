package rocks.blackblock.topper;

import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;
import rocks.blackblock.basalt.gui.texture.GuiIcons;
import rocks.blackblock.basalt.gui.texture.IconTexture;

/** What a list of items or statistics can be sorted by, in the order the sort button goes through them. */
enum SortBy {
    DEFAULT("Default", null, null),
    ALPHABETICAL("Alphabetical", GuiIcons.SORT_ALPHABETICAL, null),
    MINED("Times Mined", GuiIcons.SORT_MINED, null),
    CRAFTED("Times Crafted", GuiIcons.SORT_CRAFTED, Stats.ITEM_CRAFTED),
    USED("Times Used", GuiIcons.SORT_USED, Stats.ITEM_USED),
    BROKEN("Times Broken", GuiIcons.SORT_BROKEN, Stats.ITEM_BROKEN),
    PICKED_UP("Picked Up", GuiIcons.SORT_PICKED_UP, Stats.ITEM_PICKED_UP),
    DROPPED("Dropped", GuiIcons.SORT_DROPPED, Stats.ITEM_DROPPED);

    static final List<SortBy> ITEMS = List.of(values());
    static final List<SortBy> STATISTICS = List.of(DEFAULT, ALPHABETICAL);
    /** What Minecraft counts of an item. */
    static final List<SortBy> COUNTS = List.of(MINED, CRAFTED, USED, BROKEN, PICKED_UP, DROPPED);

    final String title;
    final @Nullable IconTexture icon;
    private final @Nullable StatType<Item> counts;

    SortBy(String title, @Nullable IconTexture icon, @Nullable StatType<Item> counts) {
        this.title = title;
        this.icon = icon;
        this.counts = counts;
    }

    /** How often a player did this with an item; what is no block was never mined. */
    int count(ServerStatsCounter stats, Item item) {
        if (counts != null) return stats.getValue(counts, item);
        return item instanceof BlockItem block ? stats.getValue(Stats.BLOCK_MINED, block.getBlock()) : 0;
    }

    /** The items as this sorts them, the most used first; those with the same count stay in the order they are in. */
    List<Catalogue.Entry> sorted(List<Catalogue.Entry> items, ServerStatsCounter stats) {
        return switch (this) {
            case DEFAULT -> items;
            case ALPHABETICAL -> items.stream().sorted(Comparator.comparing(Catalogue.Entry::name)).toList();
            // What cannot be mined at all comes after the blocks nobody mined.
            case MINED -> by(items, item -> item instanceof BlockItem ? -count(stats, item) : 1);
            default -> by(items, item -> -count(stats, item));
        };
    }

    private static List<Catalogue.Entry> by(List<Catalogue.Entry> items, Function<Item, Integer> key) {
        record Keyed(Catalogue.Entry entry, int key) {}
        return items.stream().map(entry -> new Keyed(entry, key.apply(entry.item()))).sorted(Comparator.comparingInt(Keyed::key)).map(Keyed::entry).toList();
    }

    /** Whether what this puts in front is the least rather than the most, as the first letter and the first of a catalogue are. */
    boolean ascends() {
        return this == DEFAULT || this == ALPHABETICAL;
    }

    /** The one after or before this among those a list has. */
    SortBy next(List<SortBy> among, int step) {
        return among.get(Math.floorMod(among.indexOf(this) + step, among.size()));
    }
}
