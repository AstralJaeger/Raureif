package io.github.astraljaeger.raureif.together;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The table of the wiki with all machines of other mods, against the files of the mods. */
@GameTestHolder(TogetherMod.ID)
@PrefixGameTestTemplate(false)
public final class MachineTableGameTests {
    private static final Path REPOSITORY = Path.of(System.getProperty("raureif.repository"));
    private static final Pattern NAME = Pattern.compile("`([a-z0-9_:]+)`");
    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)?");

    private MachineTableGameTests() {}

    private static JsonObject values(String file) throws IOException {
        return JsonParser.parseString(Files.readString(REPOSITORY.resolve(file))).getAsJsonObject().getAsJsonObject("values");
    }

    @GameTest(template = "empty")
    public static void theWikiListsAllMachines(GameTestHelper helper) throws IOException {
        Map<String, Set<Double>> smoke = new TreeMap<>();
        for (Map.Entry<String, JsonElement> entry :
                values("dunst/src/main/resources/data/raureif_dunst/data_maps/block/emissions.json").entrySet()) {
            JsonObject emission = entry.getValue().getAsJsonObject();
            Set<Double> amounts = new TreeSet<>();
            if (emission.has("cases")) {
                emission.getAsJsonArray("cases").forEach(part -> amounts.add(part.getAsJsonObject().get("smoke").getAsDouble()));
            } else {
                amounts.add(emission.get("smoke").getAsDouble());
            }
            amounts.remove(0.0);
            if (!entry.getKey().startsWith("minecraft:")) {
                smoke.put(entry.getKey(), amounts);
            }
        }
        Set<String> hot =
                new TreeSet<>(values("kern/src/main/resources/data/raureif_kern/data_maps/block/heat_sources.json").keySet());

        Map<String, Set<Double>> smokeInWiki = new TreeMap<>();
        Set<String> hotInWiki = new TreeSet<>();
        for (String line : Files.readAllLines(REPOSITORY.resolve("wiki/packs/machines.md"))) {
            String[] cells = line.split("\\|");
            List<String> names = cells.length < 4 ? List.of() : names(cells[1]);
            if (names.isEmpty()) {
                continue;
            }
            List<Double> numbers = NUMBER.matcher(cells[2]).results().map(MatchResult::group).map(Double::valueOf).toList();
            for (int i = 0; i < names.size(); i++) {
                if (!numbers.isEmpty()) {
                    smokeInWiki.put(names.get(i), new TreeSet<>(names.size() == numbers.size() ? numbers.subList(i, i + 1) : numbers));
                }
                if (!cells[3].strip().equals("None")) {
                    hotInWiki.add(names.get(i));
                }
            }
        }
        helper.assertValueEqual(smokeInWiki, smoke, "smoke in the wiki");
        helper.assertValueEqual(hotInWiki, hot, "heat in the wiki");
        helper.succeed();
    }

    /** The first one in full. The others can leave out the mod, or all but their last part. */
    private static List<String> names(String cell) {
        List<String> names = new ArrayList<>();
        NAME.matcher(cell).results().map(name -> name.group(1)).forEach(name -> {
            if (name.contains(":")) {
                names.add(name);
            } else if (!names.isEmpty()) {
                String first = names.get(0);
                names.add(first.substring(0, first.indexOf(':') + 1).concat(name.startsWith("_")
                        ? first.substring(first.indexOf(':') + 1, first.lastIndexOf('_')) + name
                        : name));
            }
        });
        return names;
    }
}
