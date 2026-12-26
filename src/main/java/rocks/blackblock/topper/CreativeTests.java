package rocks.blackblock.topper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.Stats;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.GameType;
import rocks.blackblock.basalt.api.Registrar;
import rocks.blackblock.basalt.api.test.GameTestOptions;
import rocks.blackblock.basalt.api.test.WorldTests;
import rocks.blackblock.basalt.gametest.GameTests;
import rocks.blackblock.basalt.kept.KeptContent;
import rocks.blackblock.basalt.kept.MissingContent;
import rocks.blackblock.basalt.permission.Permissions;

/** That the creative screen gives new items to those who may have them, and nothing to anybody else, whatever they click. */
final class CreativeTests {

    private static final int FIRST = CreativeScreen.FIRST_ITEM;

    private CreativeTests() {}

    static void register(Registrar registrar) {
        registrar.gameTest("topper_creative_command_is_for_staff", GameTestOptions.defaults().withMaxTicks(200), CreativeTests::command);
        registrar.gameTest("topper_creative_gives_new_items", CreativeTests::gives);
        registrar.gameTest("topper_creative_empties_a_full_hand", CreativeTests::empties);
        registrar.gameTest("topper_creative_throws_no_stand_in_away", GameTestOptions.defaults().withEnvironment(registrar.id("topper_kept_items")), CreativeTests::standIns);
        registrar.gameTest("topper_creative_gives_nothing_outside_creative_mode", CreativeTests::otherModes);
        registrar.gameTest("topper_creative_ends_with_the_right_to_it", CreativeTests::rightEnds);
        registrar.gameTest("topper_creative_answers_clicks_alone", CreativeTests::otherInput);
        registrar.gameTest("topper_creative_ignores_clicks_on_the_list_before", CreativeTests::late);
        registrar.gameTest("topper_creative_lists_and_sorts", CreativeTests::sorts);
        registrar.gameTest("topper_creative_does_nothing_while_it_is_looked_at", GameTestOptions.defaults().withMaxTicks(200), CreativeTests::idle);
    }

    private static Viewer opened(Viewer viewer) {
        viewer.player().openMenu(new CreativeScreen(viewer.player()));
        return viewer;
    }

    private static List<Item> all() {
        return Catalogue.current().items(null).stream().map(Catalogue.Entry::item).toList();
    }

    /** The slot of the first item on the page a stack holds more than one of. */
    private static int stackable(Viewer viewer) {
        return IntStream.range(FIRST, FIRST + CreativeScreen.PAGE).filter(slot -> viewer.menu().getSlot(slot).getItem().getMaxStackSize() == 64).findFirst().orElseThrow();
    }

    private static void command(GameTestHelper helper) {
        Viewer player = Viewer.join(helper, GameType.CREATIVE);
        UUID id = player.player().getUUID();
        PlayerList players = helper.getLevel().getServer().getPlayerList();
        Supplier<CompletableFuture<Boolean>> tries = () -> {
            CompletableFuture<Boolean> open = new CompletableFuture<>();
            return WorldTests.owner(helper, () -> {
                helper.getLevel().getServer().getCommands().performPrefixedCommand(player.player().createCommandSourceStack(), "blackblock creative");
                helper.runAfterDelay(5, () -> open.complete(player.player().containerMenu != player.player().inventoryMenu));
                return null;
            }).thenCompose(issued -> open);
        };
        WorldTests.finish(helper, tries.get().thenCompose(open -> {
            helper.assertFalse(open, "the command opens nothing for a player without the right, in creative mode either");
            // With other modules the whole of /blackblock is closed to him; whoever may use that has not got this command yet.
            return WorldTests.withGlobalState(helper, () -> {
                Permissions.install((source, node) -> source.getPlayer() == null || !source.getPlayer().getUUID().equals(id) ? null : node.equals("blackblock.command.root"));
                return null;
            }, none -> tries.get(), none -> Permissions.uninstall());
        }).thenCompose(open -> {
            helper.assertFalse(open, "nor for one who may use other commands of the modules");
            return WorldTests.withGlobalState(helper, () -> {
                player.op();
                return null;
            }, none -> tries.get(), none -> players.deop(player.player().nameAndId()));
        }).thenAccept(open -> helper.assertTrue(open, "it opens the screen for staff")));
    }

    private static void gives(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.CREATIVE, viewer -> {
            opened(viewer);
            int slot = stackable(viewer);
            Item item = viewer.menu().getSlot(slot).getItem().getItem();
            record Way(int button, ContainerInput input, int count) {}
            for (Way way : List.of(new Way(0, ContainerInput.PICKUP, 1), new Way(1, ContainerInput.PICKUP, 1), new Way(2, ContainerInput.CLONE, 64),
                new Way(0, ContainerInput.QUICK_MOVE, 64), new Way(1, ContainerInput.QUICK_MOVE, 64))) {
                viewer.click(slot, way.button, way.input);
                // The one that is shown hides lines of its tooltip and must not be what is given.
                viewer.assertCarries(new ItemStack(item, way.count), "after " + way);
                viewer.menu().setCarried(ItemStack.EMPTY);
            }
            viewer.assertPockets(0, "while all of it goes to the hand");
            viewer.click(slot);
            viewer.player().closeContainer();
            helper.assertTrue(viewer.player().getInventory().contains(new ItemStack(item)), "what the hand holds as the screen closes goes to the inventory");
        });
    }

    private static void empties(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.CREATIVE, viewer -> {
            opened(viewer).menu().setCarried(new ItemStack(Items.DIAMOND, 5));
            viewer.click(FIRST, 2, ContainerInput.CLONE);
            viewer.assertCarries(new ItemStack(Items.DIAMOND, 5), "after a middle click");
            viewer.click(FIRST, 1, ContainerInput.PICKUP);
            viewer.assertCarries(new ItemStack(Items.DIAMOND, 4), "after a right click");
            viewer.click(FIRST);
            viewer.assertCarries(ItemStack.EMPTY, "after a left click");
        });
    }

    /** What a world holds of an item no module has; test servers keep nothing of such unless they are told to. */
    private static ItemStack standIn(GameTestHelper helper) {
        CompoundTag stored = new CompoundTag();
        stored.putString("id", "nobody:heirloom");
        stored.putInt("count", 3);
        boolean before = KeptContent.keeps(true);
        try {
            return ItemStack.CODEC.parse(helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), stored).getOrThrow();
        } finally {
            KeptContent.keeps(before);
        }
    }

    /** A stand-in is the only one of what it stands for, so not even staff can click it away by mistake. */
    private static void standIns(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.CREATIVE, viewer -> {
            ItemStack standIn = standIn(helper);
            ItemStack bundle = new ItemStack(Items.BUNDLE);
            bundle.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(ItemStackTemplate.fromNonEmptyStack(standIn))));
            for (ItemStack only : List.of(standIn, bundle)) {
                helper.assertTrue(MissingContent.in(only), only + " is a stand-in or holds one");
                opened(viewer).menu().setCarried(only.copy());
                for (int button = 0; button <= 1; button++) for (ContainerInput input : List.of(ContainerInput.PICKUP, ContainerInput.QUICK_MOVE)) viewer.click(FIRST, button, input);
                viewer.click(FIRST, 2, ContainerInput.CLONE);
                viewer.assertCarries(only, "after every kind of click");
                viewer.menu().setCarried(ItemStack.EMPTY);
            }
        });
    }

    private static void clickInEveryWay(Viewer viewer) {
        for (int slot : new int[] {FIRST, FIRST + 17, FIRST + CreativeScreen.PAGE - 1}) {
            for (int button = 0; button <= 1; button++) for (ContainerInput input : List.of(ContainerInput.PICKUP, ContainerInput.QUICK_MOVE)) viewer.click(slot, button, input);
            viewer.click(slot, 2, ContainerInput.CLONE);
        }
    }

    private static void otherModes(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.CREATIVE, viewer -> {
            opened(viewer).click(FIRST);
            helper.assertFalse(viewer.carried().isEmpty(), "in creative mode a click takes something");
            viewer.menu().setCarried(ItemStack.EMPTY);
            for (GameType mode : List.of(GameType.SURVIVAL, GameType.ADVENTURE, GameType.SPECTATOR)) {
                // The screen that is open stays open, and one can be opened to look at.
                viewer.player().setGameMode(mode);
                for (int screen = 0; screen < 2; screen++) {
                    clickInEveryWay(viewer);
                    viewer.assertCarries(ItemStack.EMPTY, "in " + mode);
                    viewer.menu().setCarried(new ItemStack(Items.DIAMOND, 5));
                    clickInEveryWay(viewer);
                    viewer.assertCarries(new ItemStack(Items.DIAMOND, 5), "in " + mode + ", where it would be gone for good");
                    viewer.menu().setCarried(ItemStack.EMPTY);
                    viewer.assertPockets(0, "in " + mode);
                    opened(viewer);
                }
            }
            helper.assertValueEqual(viewer.shown(IntStream.range(FIRST, FIRST + CreativeScreen.PAGE)), all().subList(0, CreativeScreen.PAGE), "what there is to look at");
        });
    }

    private static void rightEnds(GameTestHelper helper) {
        Viewer viewer = Viewer.join(helper, GameType.CREATIVE);
        PlayerList players = helper.getLevel().getServer().getPlayerList();
        WorldTests.finish(helper, WorldTests.withGlobalState(helper, () -> {
            viewer.op();
            return null;
        }, none -> WorldTests.owner(helper, () -> {
            opened(viewer).click(FIRST);
            helper.assertFalse(viewer.carried().isEmpty(), "with the right a click takes something");
            viewer.menu().setCarried(ItemStack.EMPTY);
            return null;
        }).thenCompose(taken -> WorldTests.global(helper, () -> {
            players.deop(viewer.player().nameAndId());
            return null;
        })).thenCompose(ended -> WorldTests.owner(helper, () -> {
            viewer.click(FIRST, 0, ContainerInput.QUICK_MOVE);
            helper.assertTrue(viewer.player().containerMenu == viewer.player().inventoryMenu, "the next click closes the screen");
            viewer.assertCarries(ItemStack.EMPTY, "after the right ended");
            viewer.assertPockets(0, "after the right ended");
            // Whoever gets the screen before them without the right, by an item of a module or a bug, takes nothing either.
            opened(viewer).click(FIRST, 2, ContainerInput.CLONE);
            viewer.assertCarries(ItemStack.EMPTY, "without the right");
            viewer.assertPockets(0, "without the right");
            return null;
        })), none -> players.deop(viewer.player().nameAndId())));
    }

    /** Keys, drags and the gathering of a double-click, on the list and on slots that are not there, also from a client that is not Minecraft's. */
    private static void otherInput(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.CREATIVE, viewer -> {
            int slot = stackable(opened(viewer));
            Item item = viewer.menu().getSlot(slot).getItem().getItem();
            for (int key : IntStream.concat(IntStream.range(0, 9), IntStream.of(40, 9, 35, 41, -1)).toArray()) viewer.click(slot, key, ContainerInput.SWAP);
            for (int button = 0; button <= 1; button++) viewer.click(slot, button, ContainerInput.THROW);
            viewer.click(slot, 0, ContainerInput.PICKUP_ALL);
            viewer.click(slot, 3, ContainerInput.PICKUP);
            viewer.assertCarries(ItemStack.EMPTY, "after keys");
            viewer.assertPockets(0, "after keys");

            ItemStack three = new ItemStack(item, 3);
            viewer.menu().setCarried(three.copy());
            for (int kind = 0; kind <= 2; kind++) {
                viewer.click(AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_START, kind), ContainerInput.QUICK_CRAFT);
                for (int over = slot; over < slot + 3; over++) viewer.click(over, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_CONTINUE, kind), ContainerInput.QUICK_CRAFT);
                viewer.click(AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, AbstractContainerMenu.getQuickcraftMask(AbstractContainerMenu.QUICKCRAFT_HEADER_END, kind), ContainerInput.QUICK_CRAFT);
            }
            viewer.assertCarries(three, "after dragging it over the list");
            // A double-click in the inventory gathers all of one kind, of which the list shows one more.
            viewer.click(Viewer.INVENTORY, 0, ContainerInput.PICKUP_ALL);
            viewer.assertCarries(three, "after gathering");
            viewer.menu().setCarried(ItemStack.EMPTY);

            viewer.player().getInventory().setItem(0, three.copy());
            viewer.click(Viewer.HOTBAR, 0, ContainerInput.QUICK_MOVE);
            viewer.assertPockets(3, "after a shift-click on them");
            viewer.player().getInventory().clearContent();

            // The last page has slots without an item, and a client can name any number.
            Item last = all().getLast();
            while (!viewer.shown(IntStream.range(FIRST, FIRST + CreativeScreen.PAGE)).contains(last)) viewer.click(53);
            int empty = IntStream.range(FIRST, FIRST + CreativeScreen.PAGE).filter(each -> viewer.menu().getSlot(each).getItem().isEmpty()).findFirst().orElse(-5);
            for (int nowhere : new int[] {empty, 49, 90, 500, -1, -5, Short.MAX_VALUE, Short.MIN_VALUE}) {
                for (ContainerInput input : ContainerInput.values()) {
                    // Minecraft itself throws a client out that says a number key was pressed on a slot below zero.
                    if (nowhere < 0 && input == ContainerInput.SWAP) continue;
                    for (int button = 0; button <= 2; button++) viewer.send(nowhere, button, input, viewer.menu().getStateId());
                }
            }
            viewer.assertCarries(ItemStack.EMPTY, "after clicks on slots that are not there");
            viewer.assertPockets(0, "after clicks on slots that are not there");
        });
    }

    /** A click that was on its way as the list changed was meant for what was in that place before. */
    private static void late(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.CREATIVE, viewer -> {
            int before = opened(viewer).menu().getStateId();
            viewer.send(Section.FOOD.ordinal(), 0, ContainerInput.PICKUP, before);
            viewer.send(FIRST, 0, ContainerInput.PICKUP, before);
            viewer.assertCarries(ItemStack.EMPTY, "after a click on the list before");
            viewer.send(FIRST, 0, ContainerInput.PICKUP, viewer.menu().getStateId());
            viewer.assertCarries(new ItemStack(Catalogue.current().items(Section.FOOD).getFirst().item()), "after a click on this one");
        });
    }

    private static List<Item> leafed(Viewer viewer) {
        List<Item> seen = new ArrayList<>();
        for (List<Item> page = List.of();;) {
            List<Item> next = viewer.shown(IntStream.range(FIRST, FIRST + CreativeScreen.PAGE));
            if (next.equals(page)) return seen;
            seen.addAll(page = next);
            viewer.click(53);
        }
    }

    private static void sorts(GameTestHelper helper) {
        Viewer.asStaff(helper, GameType.SURVIVAL, viewer -> {
            opened(viewer);
            helper.assertValueEqual(leafed(viewer), all(), "every item once, page by page");
            for (Section section : Section.values()) {
                viewer.click(section.ordinal());
                helper.assertValueEqual(viewer.title(section.ordinal()), section.title, "name of the tab");
                helper.assertValueEqual(leafed(viewer), Catalogue.current().items(section).stream().map(Catalogue.Entry::item).toList(), "what is in " + section);
            }
            viewer.click(Section.FOOD.ordinal());
            List<Item> food = viewer.shown(IntStream.range(FIRST, FIRST + CreativeScreen.PAGE));
            helper.assertTrue(food.size() > 10 && food.size() < CreativeScreen.PAGE, "the food is on one page: " + food);
            helper.assertValueEqual(viewer.title(CreativeScreen.SORT + 1), "Ascending", "the order of a catalogue from its first on");
            viewer.click(CreativeScreen.SORT + 1);
            helper.assertValueEqual(viewer.title(CreativeScreen.SORT + 1), "Descending", "the order after a click");
            helper.assertValueEqual(viewer.shown(IntStream.range(FIRST, FIRST + CreativeScreen.PAGE)), food.reversed(), "the food the other way round");
            viewer.click(CreativeScreen.SORT + 1, 1, ContainerInput.PICKUP);

            viewer.click(CreativeScreen.SORT);
            helper.assertValueEqual(viewer.title(CreativeScreen.SORT), "Alphabetical", "what it is sorted by after a click");
            List<Item> byName = viewer.shown(IntStream.range(FIRST, FIRST + CreativeScreen.PAGE));
            List<String> names = byName.stream().map(item -> Catalogue.current().items(Section.FOOD).stream().filter(entry -> entry.item() == item).findFirst().orElseThrow().name()).toList();
            helper.assertValueEqual(names, names.stream().sorted().toList(), "the food by name");
            helper.assertValueEqual(viewer.title(CreativeScreen.SORT + 1), "Ascending", "the order from A to Z");
            helper.assertTrue(names.contains("mug of black coffee"), "the names are those clients draw: " + names);

            Item popsicle = food.getLast(), other = food.get(3);
            viewer.player().awardStat(Stats.ITEM_USED.get(popsicle), 7);
            viewer.player().awardStat(Stats.ITEM_USED.get(other), 9);
            while (!viewer.title(CreativeScreen.SORT).equals("Times Used")) viewer.click(CreativeScreen.SORT);
            List<Item> used = new ArrayList<>(food);
            used.removeAll(List.of(popsicle, other));
            used.addAll(0, List.of(other, popsicle));
            helper.assertValueEqual(viewer.shown(IntStream.range(FIRST, FIRST + CreativeScreen.PAGE)), used, "the food by how often it was eaten");
            helper.assertValueEqual(viewer.title(CreativeScreen.SORT + 1), "Descending", "the order from the most eaten on");
            helper.assertValueEqual(IntStream.range(0, SortBy.ITEMS.size()).mapToObj(step -> {
                viewer.click(CreativeScreen.SORT, 1, ContainerInput.PICKUP);
                return viewer.title(CreativeScreen.SORT);
            }).toList(), List.of("Times Crafted", "Times Mined", "Alphabetical", "Default", "Dropped", "Picked Up", "Times Broken", "Times Used"), "the ways to sort, backwards");
        });
    }

    /** As many players as one likes can have the screen open: it neither asks nor sends anything until somebody clicks. */
    private static void idle(GameTestHelper helper) {
        Viewer viewer = Viewer.join(helper, GameType.CREATIVE);
        CompletableFuture<Void> looked = new CompletableFuture<>();
        WorldTests.finish(helper, WorldTests.owner(helper, () -> {
            opened(viewer);
            AbstractContainerMenu menu = viewer.player().containerMenu;
            helper.runAfterDelay(5, () -> GameTests.drain(viewer.channel()));
            helper.runAfterDelay(65, () -> {
                List<Object> sent = GameTests.drain(viewer.channel()).stream().filter(packet -> packet instanceof ClientboundOpenScreenPacket
                    || packet instanceof ClientboundContainerSetContentPacket || packet instanceof ClientboundContainerSetSlotPacket).toList();
                if (viewer.player().containerMenu == menu && sent.isEmpty()) looked.complete(null);
                else looked.completeExceptionally(helper.assertionException("the screen was made again or sent " + sent));
            });
            return null;
        }).thenCompose(open -> looked));
    }
}
