package rocks.blackblock.topper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;
import rocks.blackblock.basalt.api.Registrar;
import rocks.blackblock.basalt.api.test.GameTestOptions;
import rocks.blackblock.basalt.api.test.WorldTests;

/** That the statistics screen shows a player what they did themselves, sorted and filtered as asked, and gives nothing away. */
final class StatisticsTests {

    private static final Identifier LOGS_STRIPPED = id("logs_stripped"), AFK_TIME = id("afk_time"), KEYS_USED = id("keys_used");

    private StatisticsTests() {}

    static void register(Registrar registrar) {
        registrar.gameTest("topper_statistics_command_is_for_everybody", GameTestOptions.defaults().withMaxTicks(200), StatisticsTests::command);
        registrar.gameTest("topper_statistics_are_the_players_own", StatisticsTests::own);
        registrar.gameTest("topper_statistics_of_items", StatisticsTests::items);
        registrar.gameTest("topper_statistics_hide_what_is_empty", StatisticsTests::hidden);
        registrar.gameTest("topper_statistics_are_sorted", StatisticsTests::sorted);
        registrar.gameTest("topper_statistics_are_said_in_chat", StatisticsTests::said);
        registrar.gameTest("topper_statistics_give_no_item", StatisticsTests::givesNothing);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(BlackblockTopper.NAMESPACE, path);
    }

    /** Minecraft finds a statistic by the very id it was registered with, not by one that says the same. */
    private static Stat<Identifier> stat(Identifier id) {
        return Stats.CUSTOM.get(BuiltInRegistries.CUSTOM_STAT.getValue(id));
    }

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.getValue(id(path));
    }

    /** Runs a test with a player who looks at their statistics. */
    private static void looking(GameTestHelper helper, Consumer<Viewer> test) {
        Viewer viewer = Viewer.join(helper, GameType.SURVIVAL);
        WorldTests.finish(helper, WorldTests.owner(helper, () -> {
            viewer.player().openMenu(new StatisticsScreen(viewer.player()));
            test.accept(viewer);
            return null;
        }));
    }

    private static IntStream slots() {
        return IntStream.range(0, StatisticsScreen.PAGE).map(StatisticsScreen::slot);
    }

    private static List<String> titles(Viewer viewer) {
        return slots().filter(slot -> !viewer.menu().getSlot(slot).getItem().isEmpty()).mapToObj(viewer::title).toList();
    }

    private static String name(Identifier statistic) {
        return Component.translatable("stat." + statistic.toLanguageKey()).getString();
    }

    /** What the server says of a statistic. */
    private static String line(Identifier statistic, String value) {
        return name(statistic) + ": " + value;
    }

    private static void command(GameTestHelper helper) {
        List<Viewer> viewers = List.of(Viewer.join(helper, GameType.SURVIVAL), Viewer.join(helper, GameType.SURVIVAL));
        List<String> commands = List.of("bbstats", "bbstats gui");
        for (int each = 0; each < 2; each++) {
            Viewer viewer = viewers.get(each);
            helper.getLevel().getServer().getCommands().performPrefixedCommand(viewer.player().createCommandSourceStack(), commands.get(each));
        }
        helper.runAfterDelay(5, () -> {
            for (Viewer viewer : viewers) helper.assertValueEqual(viewer.title(StatisticsScreen.HIDE), "Hide Empty Stats", "a button of the screen that opened");
            helper.succeed();
        });
    }

    private static void own(GameTestHelper helper) {
        Viewer other = Viewer.join(helper, GameType.SURVIVAL);
        other.player().awardStat(stat(LOGS_STRIPPED), 100);
        looking(helper, viewer -> {
            helper.assertValueEqual(titles(viewer).size(), Catalogue.current().statistics().size(), "statistics on the page");
            helper.assertTrue(titles(viewer).contains(line(LOGS_STRIPPED, "0")), "nobody's but their own: " + titles(viewer));
            viewer.player().awardStat(stat(LOGS_STRIPPED), 12);
            viewer.player().awardStat(stat(AFK_TIME), 72_000);
            viewer.click(StatisticsScreen.GENERAL_TAB);
            helper.assertTrue(titles(viewer).contains(line(LOGS_STRIPPED, "12")), "what they did by now: " + titles(viewer));
            helper.assertTrue(titles(viewer).contains(line(AFK_TIME, stat(AFK_TIME).format(72_000))) && !titles(viewer).contains(line(AFK_TIME, "72000")),
                "a time is told as one: " + titles(viewer));
            helper.assertValueEqual(viewer.shown(slots()), Catalogue.current().statistics().stream().map(Catalogue.Statistic::icon).toList(), "the icons");
        });
    }

    private static List<String> lines(Viewer viewer, Item item) {
        int slot = slots().filter(each -> viewer.menu().getSlot(each).getItem().is(item)).findFirst().orElseThrow(() -> viewer.helper().assertionException(item + " is not on the page"));
        return viewer.menu().getSlot(slot).getItem().getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().stream().map(Component::getString).toList();
    }

    private static void items(GameTestHelper helper) {
        looking(helper, viewer -> {
            Item block = Catalogue.current().items(null).getFirst().item();
            viewer.player().awardStat(Stats.BLOCK_MINED.get(((BlockItem) block).getBlock()), 1);
            viewer.player().awardStat(Stats.ITEM_CRAFTED.get(block), 2);
            viewer.player().awardStat(Stats.ITEM_USED.get(block), 3);
            viewer.player().awardStat(Stats.ITEM_BROKEN.get(block), 4);
            viewer.player().awardStat(Stats.ITEM_PICKED_UP.get(block), 5);
            viewer.player().awardStat(Stats.ITEM_DROPPED.get(block), 6);
            viewer.click(StatisticsScreen.ITEMS_TAB);
            helper.assertValueEqual(lines(viewer, block), List.of("- Times Mined: 1", "- Times Crafted: 2", "- Times Used: 3", "- Times Broken: 4", "- Picked Up: 5", "- Dropped: 6"),
                "what is said of " + block);
            List<Item> seen = new ArrayList<>();
            for (int page = 0; page < Math.ceilDiv(Catalogue.current().items(null).size(), StatisticsScreen.PAGE); page++) {
                seen.addAll(viewer.shown(slots()));
                viewer.click(53);
            }
            helper.assertValueEqual(seen, Catalogue.current().items(null).stream().map(Catalogue.Entry::item).toList(), "the items on all pages");
        });
    }

    private static void hidden(GameTestHelper helper) {
        looking(helper, viewer -> {
            viewer.player().awardStat(stat(KEYS_USED), 3);
            viewer.click(StatisticsScreen.HIDE);
            helper.assertValueEqual(titles(viewer), List.of(line(KEYS_USED, "3")), "statistics that are not zero");
            viewer.click(StatisticsScreen.ITEMS_TAB);
            helper.assertValueEqual(titles(viewer), List.of(), "items with which nothing was done");
            // Each of the counts is enough, that of a block mined too, which does not go by the item.
            Item block = item("ruby_block"), ruby = item("ruby"), coin = item("iron_coin");
            viewer.player().awardStat(Stats.BLOCK_MINED.get(((BlockItem) block).getBlock()), 1);
            viewer.player().awardStat(Stats.ITEM_DROPPED.get(ruby), 1);
            viewer.player().awardStat(Stats.ITEM_PICKED_UP.get(coin), 1);
            viewer.click(StatisticsScreen.ITEMS_TAB);
            helper.assertValueEqual(viewer.shown(slots()), List.of(block, coin, ruby), "items with which something was done");
            viewer.click(StatisticsScreen.HIDE);
            helper.assertValueEqual(viewer.shown(slots()).size(), StatisticsScreen.PAGE, "items once empty ones are shown again");
        });
    }

    private static void sorted(GameTestHelper helper) {
        looking(helper, viewer -> {
            List<String> names = Catalogue.current().statistics().stream().map(Catalogue.Statistic::name).toList();
            helper.assertValueEqual(names, names.stream().sorted(Comparator.naturalOrder()).toList(), "names of the statistics");
            List<String> down = titles(viewer);
            viewer.click(StatisticsScreen.SORT + 1);
            helper.assertValueEqual(titles(viewer), down.reversed(), "the statistics the other way round");
            viewer.click(StatisticsScreen.SORT + 1);
            viewer.click(StatisticsScreen.SORT);
            helper.assertValueEqual(viewer.title(StatisticsScreen.SORT), "Alphabetical", "the other way to sort statistics");
            viewer.click(StatisticsScreen.SORT);
            helper.assertValueEqual(viewer.title(StatisticsScreen.SORT), "Default", "and the only one");

            Item ruby = item("ruby"), coin = item("iron_coin");
            viewer.player().awardStat(Stats.ITEM_DROPPED.get(ruby), 8);
            viewer.player().awardStat(Stats.ITEM_DROPPED.get(coin), 9);
            viewer.click(StatisticsScreen.ITEMS_TAB);
            viewer.click(StatisticsScreen.SORT, 1, ContainerInput.PICKUP);
            helper.assertValueEqual(viewer.title(StatisticsScreen.SORT), "Dropped", "the last way to sort items");
            helper.assertValueEqual(viewer.shown(slots()).subList(0, 2), List.of(coin, ruby), "the items dropped most");
            viewer.click(StatisticsScreen.GENERAL_TAB);
            helper.assertValueEqual(viewer.title(StatisticsScreen.SORT), "Default", "how statistics are sorted, which cannot be dropped");
        });
    }

    private static void said(GameTestHelper helper) {
        looking(helper, viewer -> {
            viewer.player().awardStat(stat(LOGS_STRIPPED), 4);
            int slot = slots().filter(each -> viewer.title(each).startsWith(name(LOGS_STRIPPED))).findFirst().orElseThrow();
            viewer.told();
            viewer.click(slot);
            helper.assertValueEqual(viewer.told(), List.of(line(LOGS_STRIPPED, "4")), "what the chat says of a statistic, as it is now");
            Item first = Catalogue.current().items(null).getFirst().item();
            viewer.click(StatisticsScreen.ITEMS_TAB);
            viewer.player().awardStat(Stats.ITEM_USED.get(first), 2);
            viewer.told();
            viewer.click(StatisticsScreen.slot(0), 1, ContainerInput.PICKUP);
            helper.assertValueEqual(viewer.told(), List.of(Component.translatable(first.getDescriptionId()).getString() + " has the following statistics:", "- Times Mined: 0", "- Times Crafted: 0", "- Times Used: 2",
                "- Times Broken: 0", "- Picked Up: 0", "- Dropped: 0"), "what it says of an item");
        });
    }

    /** What stands there are pictures, for staff in creative mode as well. */
    private static void givesNothing(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.CREATIVE, viewer -> {
            viewer.player().openMenu(new StatisticsScreen(viewer.player()));
            for (int tab : new int[] {StatisticsScreen.GENERAL_TAB, StatisticsScreen.ITEMS_TAB}) {
                viewer.click(tab);
                slots().forEach(slot -> {
                    for (ContainerInput input : ContainerInput.values()) for (int button = 0; button <= 2; button++) viewer.click(slot, button, input);
                });
                viewer.assertCarries(ItemStack.EMPTY, "after every kind of click");
                viewer.assertPockets(0, "after every kind of click");
            }
        });
    }
}
