package rocks.blackblock.topper;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import rocks.blackblock.basalt.api.ModuleInfo;
import rocks.blackblock.basalt.api.Modules;

/** The items and statistics there are to show, put together from the files of all modules at the start and at every reload. */
final class Catalogue {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** What the log already said nobody has, so that a reload does not say it again; the global tick alone loads. */
    private static final Set<Identifier> TOLD = new HashSet<>();
    private static volatile Catalogue current = new Catalogue(List.of(), Map.of());

    /** Something a screen lists. */
    sealed interface Shown {}

    /** An item with the number that sorts it and its English name in small letters, by which it is sorted as well. */
    record Entry(Item item, int number, String name) implements Shown {}

    /** A statistic, the item that stands for it, the key of its name, and that name in English in small letters. */
    record Statistic(Stat<Identifier> stat, Item icon, String key, String name) implements Shown {}

    private final Map<Section, List<Entry>> sections = new EnumMap<>(Section.class);
    private final List<Entry> all;
    private final List<Statistic> statistics;
    private final Set<Identifier> unknown = new TreeSet<>();

    /** @param names the English names of the modules' things by their translation keys */
    Catalogue(Collection<CatalogueFile> files, Map<String, String> names) {
        Map<Item, Entry> each = new HashMap<>();
        for (Section section : Section.values()) {
            Map<Item, Entry> found = new HashMap<>();
            for (CatalogueFile file : files) file.sections().getOrDefault(section, Map.of()).forEach((id, number) -> {
                Item item = known(BuiltInRegistries.ITEM, id);
                if (item != null) found.put(item, new Entry(item, number, name(names, item.getDescriptionId())));
            });
            sections.put(section, sorted(found.values()));
            found.forEach(each::putIfAbsent);
        }
        all = sorted(each.values());
        List<Statistic> shown = new ArrayList<>();
        for (CatalogueFile file : files) file.statistics().forEach((id, icon) -> {
            Identifier statistic = known(BuiltInRegistries.CUSTOM_STAT, id);
            Item item = known(BuiltInRegistries.ITEM, icon);
            if (statistic == null || item == null) return;
            String key = "stat." + statistic.toLanguageKey();
            shown.add(new Statistic(Stats.CUSTOM.get(statistic), item, key, name(names, key)));
        });
        shown.sort(Comparator.comparing(Statistic::name).thenComparing(Statistic::key));
        statistics = List.copyOf(shown);
    }

    private <T> @Nullable T known(Registry<T> registry, Identifier id) {
        T found = registry.getOptional(id).orElse(null);
        if (found == null) unknown.add(id);
        return found;
    }

    private static List<Entry> sorted(Collection<Entry> entries) {
        return entries.stream().sorted(Comparator.comparingInt(Entry::number).thenComparing(entry -> BuiltInRegistries.ITEM.getKey(entry.item()))).toList();
    }

    private static String name(Map<String, String> names, String key) {
        return names.getOrDefault(key, Language.getInstance().getOrDefault(key)).toLowerCase(Locale.ROOT);
    }

    static Catalogue current() {
        return current;
    }

    /** Reads the files of the resources in force and shows what they say from now on; screens that are open keep what they show. */
    static void load(MinecraftServer server) {
        Catalogue loaded = new Catalogue(CatalogueFile.all(server.getResourceManager()).values(), names());
        loaded.tellUnknown();
        current = loaded;
        LOGGER.info("Showing {} items and {} statistics of the modules", loaded.all.size(), loaded.statistics.size());
    }

    /** Has the log name what no module has, but for what it named before, and answers that. */
    List<Identifier> tellUnknown() {
        List<Identifier> untold = unknown.stream().filter(TOLD::add).toList();
        if (!untold.isEmpty()) LOGGER.warn("The catalogues name what no installed module has, which is left out: {}", untold);
        return untold;
    }

    /** The English names the modules bring, which the server itself never reads: only clients draw them. */
    private static Map<String, String> names() {
        Map<String, String> names = new HashMap<>();
        for (String namespace : Modules.all().stream().map(ModuleInfo::namespace).distinct().toList()) {
            try {
                // Modules of one namespace each have a file of this name, and the loader they share finds all of them.
                for (URL file : Collections.list(Catalogue.class.getClassLoader().getResources("assets/" + namespace + "/lang/en_us.json"))) {
                    try (Reader reader = new InputStreamReader(file.openStream(), StandardCharsets.UTF_8)) {
                        JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(name -> names.put(name.getKey(), name.getValue().getAsString()));
                    }
                }
            } catch (IOException | JsonParseException | IllegalStateException failure) {
                LOGGER.warn("Some names of {} cannot be read; its items are sorted by their ids", namespace, failure);
            }
        }
        return names;
    }

    /** The items of a section by their numbers, or of all sections. */
    List<Entry> items(@Nullable Section section) {
        return section == null ? all : sections.get(section);
    }

    /** The statistics by their names. */
    List<Statistic> statistics() {
        return statistics;
    }

    /** What the files name and no module has. */
    Set<Identifier> unknown() {
        return Collections.unmodifiableSet(unknown);
    }
}
