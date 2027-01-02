package io.github.astraljaeger.raureif.warte.platform;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.Forecast;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.warte.domain.Distance;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What a client would only notice as a missing picture or a strange text. */
@GameTestHolder(WarteMod.ID)
@PrefixGameTestTemplate(false)
public final class AssetGameTests {
    private static final String TEMPLATE = "empty";
    private static final String TEXT = "screen.raureif_warte.";

    private AssetGameTests() {}

    private static InputStream open(String path) {
        return WarteMod.class.getResourceAsStream("/assets/raureif_warte/" + path);
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStreamReader reader = new InputStreamReader(open(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static String id(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static void checkModel(GameTestHelper helper, String model) throws IOException {
        JsonObject textures = json("models/" + ResourceLocation.parse(model).getPath() + ".json").getAsJsonObject("textures");
        for (var texture : textures.entrySet()) {
            String path = ResourceLocation.parse(texture.getValue().getAsString()).getPath();
            helper.assertTrue(open("textures/" + path + ".png") != null, model + " needs " + path);
        }
    }

    /** From each side: the box, one sign for each state, and the barometer. */
    @GameTest(template = TEMPLATE)
    public static void everyStateHasAModel(GameTestHelper helper) throws IOException {
        Set<String> needed = new TreeSet<>();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            needed.add(side.getSerializedName());
            needed.add(side.getSerializedName() + " barometer=true");
            for (Sign sign : Sign.values()) {
                needed.add(side.getSerializedName() + " sign=" + id(sign));
            }
        }
        Set<String> parts = new TreeSet<>();
        for (JsonElement each : json("blockstates/weather_station.json").getAsJsonArray("multipart")) {
            JsonObject when = each.getAsJsonObject().getAsJsonObject("when");
            StringBuilder part = new StringBuilder(when.remove("facing").getAsString());
            when.entrySet().forEach(other -> part.append(' ').append(other.getKey()).append('=').append(other.getValue().getAsString()));
            parts.add(part.toString());
            checkModel(helper, each.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString());
        }
        helper.assertValueEqual(parts, needed, "parts of the station");
        for (String item : new String[] {"weather_station", "calendar", "barometer"}) {
            checkModel(helper, "raureif_warte:item/" + item);
        }
        helper.succeed();
    }

    /** In the order of the seasons, because {@link CalendarItem#picture} counts them. */
    @GameTest(template = TEMPLATE)
    public static void theCalendarHasAPictureForEachSeason(GameTestHelper helper) throws IOException {
        var pictures = json("models/item/calendar.json").getAsJsonArray("overrides");
        helper.assertValueEqual(pictures.size(), Season.values().length, "pictures");
        for (Season season : Season.values()) {
            JsonObject picture = pictures.get(season.ordinal()).getAsJsonObject();
            String model = picture.get("model").getAsString();
            helper.assertValueEqual(model, "raureif_warte:item/calendar_" + id(season), "picture");
            helper.assertValueEqual(
                    picture.getAsJsonObject("predicate").get("raureif_warte:season").getAsInt(), season.ordinal() + 1, "number of " + model);
            checkModel(helper, model);
        }
        helper.succeed();
    }

    /** One for each kind of weather, and for all that Raureif: Wetter plans. */
    @GameTest(template = TEMPLATE)
    public static void everySkyHasAPicture(GameTestHelper helper) {
        for (String sprite : new String[] {
            "sky/calm", "sky/cold", "sky/heat", "sky/storm", "sky/fogged", "sky/haze", "sky/roof", "sky/no_weather", "sky/unknown", "sky/passes_by",
            "sky/more", "sky/raureif_wetter/blizzard", "sky/raureif_wetter/early_frost", "sky/raureif_wetter/hail", "sky/raureif_wetter/heatwave",
            "sky/raureif_wetter/late_frost", "sky/raureif_wetter/thunderstorm", "barometer", "barometer_missing", "signal_on", "signal_off"
        }) {
            helper.assertTrue(open("textures/gui/sprites/" + sprite + ".png") != null, sprite);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        Set<String> needed = new TreeSet<>(Set.of(
                "block.raureif_warte.weather_station",
                "block.raureif_warte.weather_station.hint",
                "item.raureif_warte.calendar",
                "item.raureif_warte.calendar.date",
                "item.raureif_warte.calendar.blank",
                "item.raureif_warte.barometer",
                "item.raureif_warte.barometer.hint",
                "fml.menu.mods.info.description.raureif_warte"));
        for (String name : new String[] {
            "day.today", "day.tomorrow", "day.after_tomorrow", "calm", "calm_so_far", "part", "fog", "learning", "farthest", "outlook.elsewhere",
            "outlook.goes_on", "later.goes_on", "passes_by", "unsure", "barometer", "has_barometer", "signal.on", "signal.off", "reach",
            "reach.less", "reach.half_a_day", "reach.a_day", "reach.two_days", "reach.three_days"
        }) {
            needed.add(TEXT + name);
        }
        for (StationReading.Status status : StationReading.Status.values()) {
            if (status != StationReading.Status.WATCHING) {
                needed.add(TEXT + "blind." + id(status));
            }
        }
        for (Forecast.Kind kind : Forecast.Kind.values()) {
            needed.add(TEXT + "later." + id(kind));
        }
        for (Distance distance : Distance.values()) {
            if (distance != Distance.LATER) {
                needed.add(TEXT + "outlook." + id(distance));
            }
        }
        for (String name : new String[] {"weather_station", "barometer"}) {
            needed.add("advancements.raureif_warte." + name + ".title");
            needed.add("advancements.raureif_warte." + name + ".description");
        }
        for (String language : new String[] {"en_us", "de_de"}) {
            helper.assertValueEqual(new TreeSet<>(json("lang/" + language + ".json").keySet()), needed, "texts in " + language);
        }
        helper.succeed();
    }

    /** Recipes and advancements that the game could not read would only be a line in the log. */
    @GameTest(template = TEMPLATE)
    public static void dataIsThere(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (String path : new String[] {"weather_station", "calendar", "barometer"}) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(WarteMod.ID, path);
            helper.assertTrue(server.getRecipeManager().byKey(id).isPresent(), "recipe for " + id);
        }
        for (String path : new String[] {
            "recipes/redstone/weather_station", "recipes/misc/calendar", "recipes/tools/barometer", "raureif/weather_station",
            "raureif/barometer"
        }) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(WarteMod.ID, path);
            helper.assertTrue(server.getAdvancements().get(id) != null, "advancement " + id);
        }
        helper.assertTrue(WarteMod.STATION.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE), "a pickaxe for the station");
        helper.succeed();
    }

    /** A dedicated server crashes as soon as it loads a client class. */
    @GameTest(template = TEMPLATE)
    public static void onlyTheClientPartUsesClientClasses(GameTestHelper helper) throws IOException {
        Pattern client = Pattern.compile(
                "net/minecraft/client/|net/neoforged/neoforge/client/|raureif/kern/api/client/|platform/(StationScreen|WarteClient)(?![A-Za-z])");
        Set<String> found = new TreeSet<>();
        for (var data : ModList.get().getModFileById(WarteMod.ID).getFile().getScanResult().getClasses()) {
            String name = data.clazz().getInternalName();
            try (InputStream file = WarteMod.class.getResourceAsStream("/" + name + ".class")) {
                if (!name.contains("GameTest") && client.matcher(new String(file.readAllBytes(), StandardCharsets.ISO_8859_1)).find()) {
                    found.add(name.substring(name.lastIndexOf('/') + 1).replaceAll("\\$.*", ""));
                }
            }
        }
        helper.assertValueEqual(found, Set.of("StationScreen", "WarteClient"), "classes that use the client");
        helper.succeed();
    }
}
