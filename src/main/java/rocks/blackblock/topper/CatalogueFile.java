package rocks.blackblock.topper;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.Reader;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;

/**
 * What a module says of itself in {@code data/blackblock/catalogue/<module>.json}.
 *
 * @param sections   the items of each section with their numbers, by which they are sorted
 * @param statistics the item each statistic is shown as
 * @param leftOut    the items that are in no section on purpose, by the reason why
 */
record CatalogueFile(Map<Section, Map<Identifier, Integer>> sections, Map<Identifier, Identifier> statistics, Map<String, List<Identifier>> leftOut) {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String FOLDER = "catalogue";
    private static final Codec<CatalogueFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.unboundedMap(Section.CODEC, Codec.unboundedMap(Identifier.CODEC, Codec.INT)).optionalFieldOf("sections", Map.of()).forGetter(CatalogueFile::sections),
        Codec.unboundedMap(Identifier.CODEC, Identifier.CODEC).optionalFieldOf("statistics", Map.of()).forGetter(CatalogueFile::statistics),
        Codec.unboundedMap(Codec.STRING, Identifier.CODEC.listOf()).optionalFieldOf("left_out", Map.of()).forGetter(CatalogueFile::leftOut)
    ).apply(instance, CatalogueFile::new));

    /** The files of all installed modules and data packs by their ids; one that cannot be read is left out, which the log says. */
    static Map<Identifier, CatalogueFile> all(ResourceManager resources) {
        Map<Identifier, CatalogueFile> files = new TreeMap<>();
        for (Map.Entry<Identifier, Resource> found : resources.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            try (Reader reader = found.getValue().openAsReader()) {
                files.put(found.getKey(), CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow(JsonParseException::new));
            } catch (IOException | JsonParseException failure) {
                LOGGER.error("The catalogue {} cannot be read, so nothing in it is shown", found.getKey(), failure);
            }
        }
        return files;
    }

    /** The items it speaks of, whether it shows them or not. */
    Set<Identifier> items() {
        Set<Identifier> items = new TreeSet<>();
        sections.values().forEach(section -> items.addAll(section.keySet()));
        leftOut.values().forEach(items::addAll);
        return items;
    }
}
