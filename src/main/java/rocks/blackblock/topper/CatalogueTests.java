package rocks.blackblock.topper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import rocks.blackblock.basalt.api.ContentEvents;
import rocks.blackblock.basalt.api.ModuleInfo;
import rocks.blackblock.basalt.api.Modules;
import rocks.blackblock.basalt.api.Registrar;
import rocks.blackblock.basalt.api.test.WorldTests;

/** That the files of the modules leave nothing out, and what becomes of a file that names what nobody has. */
final class CatalogueTests {

    private static final String PREFIX = "blackblock_";

    private CatalogueTests() {}

    static void register(Registrar registrar) {
        registrar.gameTest("topper_every_item_is_in_one_catalogue", CatalogueTests::complete);
        registrar.gameTest("topper_every_statistic_has_an_icon", CatalogueTests::icons);
        registrar.gameTest("topper_unknown_things_are_left_out_and_told_once", CatalogueTests::unknown);
        registrar.gameTest("topper_a_reload_reads_the_catalogues", CatalogueTests::reload);
    }

    private static Map<Identifier, CatalogueFile> files(GameTestHelper helper) {
        return CatalogueFile.all(helper.getLevel().getServer().getResourceManager());
    }

    private static List<Identifier> ofModules(Iterable<Identifier> ids) {
        List<Identifier> found = new ArrayList<>();
        for (Identifier id : ids) if (id.getNamespace().equals(BlackblockTopper.NAMESPACE)) found.add(id);
        return found;
    }

    /** Whoever adds an item says in his module's file where it goes, or why nowhere. */
    private static void complete(GameTestHelper helper) {
        Map<Identifier, CatalogueFile> files = files(helper);
        List<String> wrong = new ArrayList<>();
        for (ModuleInfo module : Modules.all()) {
            if (!module.id().startsWith(PREFIX) || module.id().equals(PREFIX + "topper")) continue;
            Identifier file = Identifier.fromNamespaceAndPath(BlackblockTopper.NAMESPACE, "catalogue/" + module.id().substring(PREFIX.length()) + ".json");
            if (!files.containsKey(file)) wrong.add(module.id() + " has no " + file);
        }
        Map<Identifier, List<Identifier>> places = new TreeMap<>();
        files.forEach((name, file) -> file.items().forEach(item -> places.computeIfAbsent(item, none -> new ArrayList<>()).add(name)));
        for (Identifier item : ofModules(BuiltInRegistries.ITEM.keySet())) {
            List<Identifier> in = places.getOrDefault(item, List.of());
            if (in.size() != 1) wrong.add(item + " is in " + (in.isEmpty() ? "no catalogue" : "several: " + in));
        }
        files.forEach((name, file) -> file.leftOut().values().forEach(left -> left.forEach(item -> {
            if (!BuiltInRegistries.ITEM.containsKey(item)) wrong.add(name + " leaves out " + item + ", which nobody has");
            if (file.sections().values().stream().anyMatch(section -> section.containsKey(item))) wrong.add(name + " both shows and leaves out " + item);
        })));
        Catalogue.current().unknown().forEach(unknown -> wrong.add(unknown + " is in a catalogue, and nobody has it"));
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " things are wrong in data/blackblock/catalogue of the modules: " + wrong);
        helper.succeed();
    }

    private static void icons(GameTestHelper helper) {
        List<Identifier> shown = Catalogue.current().statistics().stream().map(statistic -> statistic.stat().getValue()).toList();
        List<Identifier> without = ofModules(BuiltInRegistries.CUSTOM_STAT.keySet()).stream().filter(id -> !shown.contains(id)).toList();
        helper.assertTrue(without.isEmpty(), "statistics without an icon in a catalogue: " + without);
        List<String> nameless = Catalogue.current().statistics().stream().filter(statistic -> statistic.name().equals(statistic.key())).map(Catalogue.Statistic::key).toList();
        helper.assertTrue(nameless.isEmpty(), "statistics without a name: " + nameless);
        helper.succeed();
    }

    private static void unknown(GameTestHelper helper) {
        Identifier nobodys = Identifier.fromNamespaceAndPath("nobody", "thing"), bread = Identifier.withDefaultNamespace("bread");
        CatalogueFile file = new CatalogueFile(Map.of(Section.FOOD, Map.of(nobodys, 1, bread, 2)), Map.of(nobodys, bread), Map.of());
        Catalogue catalogue = new Catalogue(List.of(file), Map.of());
        helper.assertValueEqual(catalogue.items(null).stream().map(Catalogue.Entry::item).toList(), List.of(Items.BREAD), "what is left to show");
        helper.assertTrue(catalogue.statistics().isEmpty(), "a statistic nobody counts is not shown");
        WorldTests.finish(helper, WorldTests.global(helper, () -> {
            helper.assertValueEqual(catalogue.tellUnknown(), List.of(nobodys), "what the log is told");
            helper.assertValueEqual(new Catalogue(List.of(file), Map.of()).tellUnknown(), List.of(), "what it is told after a reload");
            return null;
        }));
    }

    private static void reload(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        WorldTests.finish(helper, WorldTests.global(helper, () -> {
            Catalogue before = Catalogue.current();
            ContentEvents.resourcesReloaded(server);
            helper.assertTrue(Catalogue.current() != before, "a reload reads the files again");
            helper.assertValueEqual(Catalogue.current().items(null), before.items(null), "and finds what is in them");
            return null;
        }));
    }
}
