package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import com.sun.management.ThreadMXBean;
import dev.latvian.mods.kubejs.core.WithPersistentData;
import dev.latvian.mods.kubejs.server.ServerScriptManager;
import io.github.astraljaeger.raureif.dunst.api.AcidRainStartingEvent;
import io.github.astraljaeger.raureif.dunst.api.AirQuality;
import io.github.astraljaeger.raureif.dunst.api.AirQualityChangedEvent;
import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ComfortRangeEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureDamageEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.api.ExposureStageChangedEvent;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.ClimateSource;
import io.github.astraljaeger.raureif.kern.api.Season;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.github.astraljaeger.raureif.wasser.api.DroughtEndedEvent;
import io.github.astraljaeger.raureif.wasser.api.DroughtStartingEvent;
import io.github.astraljaeger.raureif.wasser.api.WaterSourceFormedEvent;
import io.github.astraljaeger.raureif.wetter.api.HailDamageCropEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherAnnouncedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherApi;
import io.github.astraljaeger.raureif.wetter.api.WeatherEndedEvent;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventInfo;
import io.github.astraljaeger.raureif.wetter.api.WeatherEventType;
import io.github.astraljaeger.raureif.wetter.api.WeatherStartedEvent;
import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import io.github.astraljaeger.raureif.zeit.api.BlockAgedEvent;
import io.github.astraljaeger.raureif.zeit.api.BlockAgingEvent;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real scripts that KubeJS loads. {@link ScriptSession} undoes everything. */
@GameTestHolder(BrueckeKubeJsMod.ID)
@PrefixGameTestTemplate(false)
public final class ScriptGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "kubejs";
    private static final BlockState BRICKS = Blocks.STONE_BRICKS.defaultBlockState();
    private static final BlockState MOSSY = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();

    private ScriptGameTests() {}

    /** Or the log would call it newer, or stay silent about a version that nobody has tested. */
    @GameTest(template = TEMPLATE)
    public static void testedVersionIsTheOneHere(GameTestHelper helper) {
        var mods = ModList.get();
        helper.assertValueEqual(
                BrueckeKubeJsMod.testedVersion(mods.getModContainerById(BrueckeKubeJsMod.ID).orElseThrow()),
                mods.getModContainerById("kubejs").orElseThrow().getModInfo().getVersion().toString(),
                "version");
        helper.succeed();
    }

    /** On a date, and back to the current one at the end. */
    private static void setDate(ScriptSession session, String season, int day) {
        SeasonInfo now = ClimateApi.get().season(session.level);
        session.later(() -> session.run("raureif season set " + KernEvents.text(now.season()) + " " + now.dayOfSeason()));
        session.run("raureif season set " + season + " " + day);
    }

    private static WeatherEventInfo info(ServerLevel level, WeatherEventType type, int startsIn, int endsIn) {
        long now = ClimateApi.get().calendarTime(level);
        return new WeatherEventInfo(type, now, now + startsIn, now + endsIn);
    }

    /** Each event of the API once, by the name that it has in scripts. */
    private static Map<String, Event> events(ScriptSession session, ServerPlayer player) {
        ServerLevel level = session.level;
        BlockPos pos = session.at(1, 0, 1);
        ChunkPos chunk = new ChunkPos(3, -4);
        BlockState wheat = Blocks.WHEAT.defaultBlockState();
        Map<String, Event> events = new LinkedHashMap<>();
        events.put("weatherAnnounced", new WeatherAnnouncedEvent(level, info(level, WeatherEventType.HAIL, 2_400, 6_000)));
        events.put("weatherStarted", new WeatherStartedEvent(level, info(level, WeatherEventType.LATE_FROST, 0, 100)));
        events.put("weatherEnded", new WeatherEndedEvent(level, info(level, WeatherEventType.HEATWAVE, -50, 0), true));
        events.put("hailDamagesCrop", new HailDamageCropEvent(level, pos, wheat, wheat));
        events.put(
                "exposureStageChanged",
                new ExposureStageChangedEvent(player, ExposureStage.NOTICEABLE, ExposureStage.STRONG, true));
        events.put("exposureDamage", new ExposureDamageEvent(player, false));
        events.put("comfortRange", new ComfortRangeEvent(player));
        events.put("droughtStarting", new DroughtStartingEvent(level));
        events.put("droughtEnded", new DroughtEndedEvent(level, true));
        events.put("waterSourceFormed", new WaterSourceFormedEvent(level, pos, true));
        events.put("airQualityChanged", new AirQualityChangedEvent(level, chunk, AirQuality.SMOG, AirQuality.HEAVY_SMOG));
        events.put("acidRainStarting", new AcidRainStartingEvent(level, chunk));
        events.put("blockAging", new BlockAgingEvent(level, pos, BRICKS, MOSSY));
        events.put("blockAged", new BlockAgedEvent(level, pos, BRICKS, MOSSY));
        return events;
    }

    /** What each one carries, as in the table of the wiki. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eachEventReachesScripts(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            BlockPos pos = session.at(1, 0, 1);
            session.set(pos, Blocks.WATER.defaultBlockState());
            ServerPlayer player = session.join(session.at(1, 5, 1));
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("weatherAnnounced", "e.type, e.startsIn, e.endsIn, e.level.dimension");
            fields.put("weatherStarted", "e.type, e.startsIn, e.endsIn, e.level.dimension");
            fields.put("weatherEnded", "e.type, e.hasStarted(), e.level.dimension");
            fields.put("hailDamagesCrop", "e.block.id, e.before.block.id, e.after.block.id, e.pos.x == " + pos.getX());
            fields.put("exposureStageChanged", "e.player.username, e.previous, e.stage, e.worse, e.hot");
            fields.put("exposureDamage", "e.player.username, e.hot");
            fields.put("comfortRange", "e.player.username");
            fields.put("droughtStarting", "e.level.dimension");
            fields.put("droughtEnded", "e.byRain, e.level.dimension");
            fields.put("waterSourceFormed", "e.block.id, e.free, e.pos.y == " + pos.getY());
            fields.put("airQualityChanged", "e.previous, e.quality, e.chunk.x, e.chunk.z");
            fields.put("acidRainStarting", "e.chunk.x, e.chunk.z, e.level.dimension");
            fields.put("blockAging", "e.block.id, e.before.block.id, e.after.block.id");
            fields.put("blockAged", "e.block.id, e.before.block.id, e.after.block.id");
            fields.forEach((name, values) ->
                    session.write("RaureifEvents." + name + "(e => Heard.add(['" + name + "', " + values + "].join(' ')))"));
            String date = "[e.season, e.date.day, e.date.length, e.date.dayOfYear, e.previousDate.season, e.level.dimension].join(' ')";
            session.write("RaureifEvents.seasonChanged(e => Heard.add('season ' + " + date + "))");
            session.write("RaureifEvents.dayChanged(e => Heard.add('day ' + " + date + "))");
            session.reload().assertNoErrors("while loading");

            events(session, player).values().forEach(NeoForge.EVENT_BUS::post);
            session.assertHeard(
                    "of each event",
                    "weatherAnnounced hail 2400 6000 minecraft:overworld",
                    "weatherStarted late_frost 0 100 minecraft:overworld",
                    "weatherEnded heatwave true minecraft:overworld",
                    "hailDamagesCrop minecraft:water minecraft:wheat minecraft:wheat true",
                    "exposureStageChanged script-tester noticeable strong true true",
                    "exposureDamage script-tester false",
                    "comfortRange script-tester",
                    "droughtStarting minecraft:overworld",
                    "droughtEnded true minecraft:overworld",
                    "waterSourceFormed minecraft:water true true",
                    "airQualityChanged smog heavy_smog 3 -4",
                    "acidRainStarting 3 -4 minecraft:overworld",
                    "blockAging minecraft:water minecraft:stone_bricks minecraft:mossy_stone_bricks",
                    "blockAged minecraft:water minecraft:stone_bricks minecraft:mossy_stone_bricks");
            setDate(session, "summer", 3);
            Heard.take();
            int length = ClimateApi.get().season(session.level).seasonLength();
            session.run("raureif season set winter 2");
            String now = "winter 2 " + length + " " + (3 * length + 2) + " summer minecraft:overworld";
            session.assertHeard("of a new season", "season " + now, "day " + now);
            session.assertNoErrors("afterwards");
            helper.assertValueEqual(
                    RaureifEvents.GROUP.getHandlers().keySet(),
                    Stream.concat(fields.keySet().stream(), Stream.of("seasonChanged", "dayChanged")).collect(Collectors.toSet()),
                    "events that this test knows");
        }
        helper.succeed();
    }

    /** A script can prevent what the API can prevent, and is told if it tries that with something else. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void scriptsCanPreventEvents(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            ServerPlayer player = session.join(session.at(1, 5, 1));
            RaureifEvents.GROUP.getHandlers().keySet().forEach(name -> session.write("RaureifEvents." + name + "(e => e.cancel())"));
            session.reload();
            events(session, player).forEach((name, event) -> {
                NeoForge.EVENT_BUS.post(event);
                boolean isPrevented = event instanceof ICancellableEvent cancellable && cancellable.isCanceled();
                helper.assertValueEqual(isPrevented, event instanceof ICancellableEvent, "prevented: " + name);
                if (isPrevented) {
                    session.assertNoErrors("of " + name);
                } else {
                    // KubeJS adds a second line without the place.
                    List<String> errors = ScriptSession.errors();
                    helper.assertTrue(
                            errors.size() == 2 && errors.getFirst().matches(".*test_\\d+\\.js:1.*not cancellable.*"),
                            "error of " + name + ": " + errors);
                    ScriptSession.clearErrors();
                }
            });
            session.deleteScripts();
            session.reload();
            events(session, player).forEach((name, event) -> {
                NeoForge.EVENT_BUS.post(event);
                helper.assertFalse(
                        event instanceof ICancellableEvent cancellable && cancellable.isCanceled(), "prevented without a script: " + name);
            });
        }
        helper.succeed();
    }

    /** Names of seasons and so on, one or several. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void scriptsCanChooseByName(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            session.write("""
                    RaureifEvents.weatherStarted('hail', e => Heard.add('one ' + e.type))
                    RaureifEvents.weatherStarted(['hail', 'heatwave'], e => Heard.add('two ' + e.type))
                    RaureifEvents.weatherStarted(e => Heard.add('all ' + e.type))
                    RaureifEvents.airQualityChanged('heavy_smog', e => Heard.add('air ' + e.quality))
                    """).reload();
            for (WeatherEventType type : List.of(WeatherEventType.HAIL, WeatherEventType.HEATWAVE, WeatherEventType.BLIZZARD)) {
                NeoForge.EVENT_BUS.post(new WeatherStartedEvent(session.level, info(session.level, type, 0, 10)));
            }
            for (AirQuality quality : AirQuality.values()) {
                NeoForge.EVENT_BUS.post(new AirQualityChangedEvent(session.level, new ChunkPos(0, 0), AirQuality.CLEAR, quality));
            }
            session.assertHeard(
                    "by name", "one hail", "two hail", "all hail", "two heatwave", "all heatwave", "all blizzard", "air heavy_smog");
            session.assertNoErrors("afterwards");
            // The names are those of the API, or valueOf would fail for a script some day.
            helper.assertValueEqual(RaureifEvents.WEATHER, names(WeatherEventType.values()), "weather events");
            helper.assertValueEqual(RaureifEvents.STAGES, names(ExposureStage.values()), "stages");
            helper.assertValueEqual(RaureifEvents.AIR, names(AirQuality.values()), "air");
            helper.assertValueEqual(
                    RaureifEvents.SEASONS, names(Season.values()), "seasons");
        }
        helper.succeed();
    }

    private static List<String> names(Enum<?>[] values) {
        return Stream.of(values).map(value -> value.name().toLowerCase(Locale.ROOT)).toList();
    }

    /** Through a script, and the same as the API says. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void queriesAnswer(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            BlockPos pos = session.at(1, 0, 1);
            ServerPlayer player = session.join(pos);
            session.changesWeather();
            setDate(session, "summer", 5);
            session.run("raureif event stop");
            session.set(pos.above(4), Blocks.GLASS.defaultBlockState());
            session.set(pos.east(7), Blocks.MAGMA_BLOCK.defaultBlockState());
            BlockPos device = pos.east(40).above(12);
            session.later(() -> ClimateApi.get().setSources(session.level, device));
            session.level.getChunk(device); // the device needs it
            ClimateApi.get().setSources(session.level, device, ClimateSource.warm(12), ClimateSource.cold(12));
            session.write("""
                    ItemEvents.rightClicked('minecraft:stick', e => {
                      const l = e.level, p = e.player
                      const add = (name, value) => Heard.add(name + ': ' + value)
                      add('season', Raureif.season(l).season === 'summer' && Raureif.season(l).day == 5)
                      add('temperature', Raureif.temperature(l, p))
                      add('places', [p, p.block, p.blockPosition(), [p.x, p.y, p.z], p.position()].map(x => Raureif.temperature(l, x) == Raureif.temperature(l, p)).join())
                      add('roof', Raureif.isSheltered(l, p) + ' ' + Raureif.isSheltered(l, p.block.offset(2, 0, 0)))
                      add('heat', [Raureif.hasHeatSource(l, p), Raureif.hasHeatSource(l, p, 6), Raureif.hasHeatSource(l, p, 16)].join())
                      const far = p.block.offset(40, 0, 0)
                      add('devices', [Raureif.hasHeatSource(l, far), Raureif.hasHeatSource(l, far, 16), Raureif.isCooled(l, far), Raureif.isCooled(l, p)].join())
                      add('weather', Raureif.weather(l))
                      add('start', Raureif.startWeather(l, 'hail'))
                      add('now', [Raureif.weather(l).type, Raureif.weather(l).running, Raureif.weather(l).startsIn, Raureif.weather(l).endsIn > 0].join())
                      add('stop', Raureif.stopWeather(l) + ' ' + Raureif.stopWeather(l))
                      add('warn', Raureif.startWeather(l, 'hail', true))
                      add('soon', [Raureif.weather(l).running, Raureif.weather(l).startsIn].join())
                      add('stop', Raureif.stopWeather(l))
                      add('next', typeof Raureif.nextWeather(l))
                      add('exposure', Raureif.exposure(p))
                      add('comfort', [Raureif.comfortRange(p).coldest, Raureif.comfortRange(p).hottest].join())
                      add('drought', Raureif.isDrought(l))
                      add('water', Raureif.waterReserve(l, p).most > 0)
                      add('air', Raureif.airQuality(l, p))
                      add('aging', Raureif.nextAging(l, p))
                    })
                    """).reload();
            session.click(player, "minecraft:stick");
            session.assertNoErrors("of queries");
            session.assertHeard(
                    "from queries",
                    "season: true",
                    "temperature: " + number(ClimateApi.get().temperature(session.level, pos)),
                    "places: true,true,true,true,true",
                    "roof: true false",
                    "heat: true,false,true",
                    "devices: true,false,true,false",
                    "weather: null",
                    "start: true",
                    "now: hail,true,0,true",
                    "stop: true false",
                    "warn: true",
                    "soon: false,2400",
                    "stop: true",
                    "next: object",
                    "exposure: 0",
                    "comfort: 0,32",
                    "drought: false",
                    "water: true",
                    "air: clear",
                    "aging: null");
        }
        helper.succeed();
    }

    /** As JavaScript writes it. */
    private static String number(float value) {
        double number = value;
        return number == Math.rint(number) ? String.valueOf((long) number) : String.valueOf(number);
    }

    // Mistakes

    /** Everything that a script can get wrong. The game goes on, and the log says what and where. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void mistakesAreReportedWithTheirLine(GameTestHelper helper) {
        Map<String, String> loading = new LinkedHashMap<>();
        loading.put("RaureifEvents.seasonChanged('wintr', e => {})", "Expected the name of a season, one of [spring, summer, fall, winter], but got 'wintr'");
        loading.put("RaureifEvents.seasonChanged('Winter', e => {})", "but got 'Winter'");
        loading.put("RaureifEvents.weatherStarted(['hail', 'rain'], e => {})", "but got 'rain'");
        loading.put("RaureifEvents.weatherStarted(5, e => {})", "one of [late_frost,");
        loading.put("RaureifEvents.airQualityChanged({}, e => {})", "one of [clear,");
        loading.put("RaureifEvents.seasonChanged(null, e => {})", "got null as a name");
        loading.put("RaureifEvents.seasonChanged(undefined, e => {})", "got undefined as a name");
        loading.put("RaureifEvents.seasonChanged([], e => {})", "a list of names that is empty");
        loading.put("RaureifEvents.seasonChanged(['winter', null], e => {})", "a list of names that is empty or has a gap");
        loading.put("RaureifEvents.seasonChanged('winter')", "needs a function");
        loading.put("RaureifEvents.seasonChanged()", "needs a function");
        loading.put("RaureifEvents.seasonChanged(e => {}, 'winter')", "needs a function");
        loading.put("RaureifEvents.seasonChanged('winter', 'spring', e => {})", "not 3 values");
        loading.put("RaureifEvents.dayChanged('winter', e => {})", "RaureifEvents.dayChanged");
        loading.put("RaureifEvents.sesonChanged(e => {})", "Unknown event 'RaureifEvents.sesonChanged'");
        try (ScriptSession session = new ScriptSession(helper)) {
            loading.forEach((script, message) -> {
                session.deleteScripts();
                session.write("\n\n" + script + "\nHeard.add('goes on')").reload();
                session.assertError("of " + script, message, ".js#3");
                session.assertHeard("after " + script, "goes on");
                NeoForge.EVENT_BUS.post(new WeatherStartedEvent(session.level, info(session.level, WeatherEventType.BLIZZARD, 0, 10)));
                session.assertNoErrors("later of " + script);
            });
        }

        Map<String, String> running = new LinkedHashMap<>();
        running.put("Raureif.season(null)", "Expected a dimension of the server, such as event.level, but got null");
        running.put("Raureif.season(undefined)", "Expected a dimension of the server");
        running.put("Raureif.season('minecraft:overworld')", "but got 'minecraft:overworld'");
        running.put("Raureif.season()", "season");
        running.put("Raureif.temperature(e.level)", "temperature");
        running.put("Raureif.temperature(e.level, null)", "Expected a place, such as event.block, a player or [x, y, z], but got null");
        running.put("Raureif.temperature(e.level, 'here')", "but got 'here'");
        running.put("Raureif.temperature(e.level, [1, 2])", "Expected a place");
        running.put("Raureif.temperature(e.level, [1, 'a', 2])", "Expected a number, but got 'a'");
        running.put("Raureif.temperature(e.level, [1, NaN, 2])", "Expected a number");
        running.put("Raureif.temperature(e.level, [30000000, 70, 0])", "is not loaded");
        running.put("Raureif.temperature(e.level, [0, 100000, 0])", "is not loaded, or it is above or below the world");
        running.put("Raureif.isSheltered(e.player, e.player)", "Expected a dimension");
        running.put("Raureif.hasHeatSource(e.level, e.player, 17)", "Expected a number from 0 to 16, but got 17");
        running.put("Raureif.hasHeatSource(e.level, e.player, -1)", "from 0 to 16");
        running.put("Raureif.hasHeatSource(e.level, e.player, null)", "Expected a number, but got null");
        running.put("Raureif.isCooled(e.level, null)", "Expected a place");
        running.put("Raureif.startWeather(e.level, 'rain')", "Expected the name of a weather event");
        running.put("Raureif.startWeather(e.level, null)", "but got null");
        running.put("Raureif.startWeather(e.level, 'hail', 'yes')", "Expected true or false, but got 'yes'");
        running.put("Raureif.stopWeather(5)", "Expected a dimension");
        running.put("Raureif.exposure('Steve')", "Expected a player on the server, such as event.player, but got 'Steve'");
        running.put("Raureif.comfortRange(e.level)", "Expected a player");
        running.put("Raureif.waterReserve(e.level, e.level)", "Expected a place");
        running.put("Raureif.nextAging(null, null)", "Expected a dimension");
        running.put("Raureif.raining(e.level)", "raining");
        running.put("e.player.nothing.more", "more");
        running.put("throw 'my own'", "my own");
        try (ScriptSession session = new ScriptSession(helper)) {
            ServerPlayer player = session.join(session.at(1, 0, 1));
            running.forEach((script, message) -> {
                session.deleteScripts();
                session.write("ItemEvents.rightClicked('minecraft:stick', e => {\n\n  " + script + "\n  Heard.add('too far')\n})\n"
                                + "ItemEvents.rightClicked('minecraft:stick', e => Heard.add('another'))")
                        .reload();
                session.assertNoErrors("while loading " + script);
                session.click(player, "minecraft:stick");
                session.assertError("of " + script, message, ".js#3");
                session.assertHeard("after " + script, "another");
            });
            helper.assertTrue(WeatherApi.get().currentEvent(session.level) == null, "nothing has started");
        }
        helper.succeed();
    }

    /** Errors in the function for each event. What Raureif does goes on as if there were no script. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void errorsInListenersChangeNothing(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            ServerPlayer player = session.join(session.at(1, 5, 1));
            RaureifEvents.GROUP.getHandlers().keySet().forEach(name -> session.write("\nRaureifEvents." + name + "(e => {\n  e.nothing.more\n})"));
            session.reload();
            events(session, player).forEach((name, event) -> {
                for (int i = 0; i < 2; i++) {
                    NeoForge.EVENT_BUS.post(event);
                    session.assertError("in " + name, "RaureifEvents." + name, ".js#3");
                }
                helper.assertFalse(event instanceof ICancellableEvent cancellable && cancellable.isCanceled(), "prevented: " + name);
            });
            session.deleteScripts();
            for (String degrees : List.of("null", "'warm'", "NaN", "Infinity", "101", "-101", "e")) {
                session.deleteScripts();
                session.write("RaureifEvents.comfortRange(e => {\n  e.addColdProtection(3)\n  e.addHeatProtection(" + degrees + ")\n})").reload();
                helper.assertValueEqual(ExposureApi.get().comfortRange(player), new ComfortRange(-3, 32), "range with " + degrees);
                session.assertError("with " + degrees, "Expected a number", ".js#3");
            }
        }
        helper.succeed();
    }

    /** A script can keep an event. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void protectionThatComesTooLateIsReported(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            ServerPlayer player = session.join(session.at(1, 5, 1));
            session.write("let kept\nRaureifEvents.comfortRange(e => { kept = e; e.addColdProtection(2) })\n"
                            + "ItemEvents.rightClicked('minecraft:stick', e => kept.addColdProtection(5))")
                    .reload();
            helper.assertValueEqual(ExposureApi.get().comfortRange(player), new ComfortRange(-2, 32), "in time");
            session.click(player, "minecraft:stick");
            session.assertError("of protection after the event", "This is too late", ".js#3");
        }
        helper.succeed();
    }

    /** Scripts that cause the event that they listen to. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void endlessLoopsAreCut(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            ServerPlayer player = session.join(session.at(1, 5, 1));
            session.write("RaureifEvents.comfortRange(e => { Heard.add('x'); Raureif.comfortRange(e.player) })").reload();
            ExposureApi.get().comfortRange(player);
            helper.assertValueEqual(Heard.take().size(), 8, "times in one go");
            session.assertError("of a loop", "RaureifEvents.comfortRange: a script causes this event while it is told of it");
            ExposureApi.get().comfortRange(player);
            helper.assertValueEqual(Heard.take().size(), 8, "times in the next go");

            session.deleteScripts();
            session.changesWeather();
            session.write("""
                    const again = e => { Heard.add(e.type); Raureif.startWeather(e.level, 'hail') }
                    RaureifEvents.weatherAnnounced(again)
                    RaureifEvents.weatherStarted(again)
                    RaureifEvents.weatherEnded(again)
                    """).reload();
            WeatherApi.get().start(session.level, WeatherEventType.HAIL, false);
            session.step(50);
            // It goes on with each tick, but never within one.
            helper.assertTrue(Heard.take().size() <= 200, "times in 50 ticks");
            session.assertNoErrors("of a loop with the weather");
        }
        helper.succeed();
    }

    /** Without a listener, nothing is even prepared for scripts. Memory can be counted exactly, unlike time. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eventsWithoutListenersPrepareNothing(GameTestHelper helper) {
        try (ScriptSession session = new ScriptSession(helper)) {
            ServerPlayer player = session.join(session.at(1, 5, 1));
            session.write("RaureifEvents.dayChanged(e => {})").reload();
            Part nothing = new Part("test of a listener that does nothing");
            nothing.listen(NothingTestEvent.class, event -> {});
            long usual = bytes(new NothingTestEvent());
            events(session, player).forEach((name, event) -> {
                long bytes = bytes(event);
                helper.assertTrue(bytes <= usual + 8, name + " takes " + bytes + " bytes, not " + usual);
            });
        }
        helper.succeed();
    }

    public static final class NothingTestEvent extends Event {}

    /** Memory for telling all listeners of an event once. */
    private static long bytes(Event event) {
        int times = 1_000;
        ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        NeoForge.EVENT_BUS.post(event); // loads classes
        long before = threads.getCurrentThreadAllocatedBytes();
        for (int i = 0; i < times; i++) {
            NeoForge.EVENT_BUS.post(event);
        }
        return (threads.getCurrentThreadAllocatedBytes() - before) / times;
    }

    public static final class PartTestEvent extends Event {}

    /** As if an update of KubeJS had removed a method. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void changedKubeJsSwitchesOnlyOnePartOff(GameTestHelper helper) {
        List<String> calls = new ArrayList<>();
        Part broken = new Part("test of a changed KubeJS");
        broken.listen(PartTestEvent.class, event -> {
            calls.add("broken");
            throw new NoSuchMethodError("test");
        });
        Part other = new Part("test of another part");
        other.listen(PartTestEvent.class, event -> calls.add("other"));
        NeoForge.EVENT_BUS.post(new PartTestEvent());
        NeoForge.EVENT_BUS.post(new PartTestEvent());
        helper.assertValueEqual(calls, List.of("broken", "other", "other"), "calls");
        helper.assertTrue(!broken.isOn() && other.isOn(), "only one part is off");
        helper.succeed();
    }

    // Loading

    /** Listeners must neither be lost nor doubled, whatever loads the scripts again. */
    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 2_400)
    public static void scriptsAreLoadedAgain(GameTestHelper helper) {
        ScriptSession session = new ScriptSession(helper);
        session.write("Heard.add('loaded'); RaureifEvents.droughtEnded(e => Heard.add('heard ' + e.byRain))");
        try {
            for (int i = 0; i < 3; i++) {
                session.reload();
                assertHeardOnce(session, "after /kubejs reload server-scripts");
            }
            // What the game does for each world that is opened: other resources and another manager for the scripts.
            for (int world = 0; world < 3; world++) {
                ServerScriptManager.createPackResources(session.server.getResourceManager().listPacks().toList());
                ServerScriptManager.release();
                assertHeardOnce(session, "in world " + world);
            }
            session.deleteScripts();
            session.reload();
            NeoForge.EVENT_BUS.post(new DroughtEndedEvent(session.level, false));
            session.assertHeard("without the script");
            session.write("Heard.add('loaded'); RaureifEvents.droughtEnded(e => Heard.add('heard ' + e.byRain))");
        } catch (RuntimeException | Error e) {
            session.close();
            throw e;
        }
        List<String> packs = new ArrayList<>(session.server.getPackRepository().getSelectedIds());
        session.server.reloadResources(packs).thenRunAsync(
                () -> {
                    try (session) {
                        assertHeardOnce(session, "after /reload");
                    }
                    helper.succeed();
                },
                session.server);
    }

    private static void assertHeardOnce(ScriptSession session, String when) {
        NeoForge.EVENT_BUS.post(new DroughtEndedEvent(session.level, true));
        List<String> heard = Heard.take();
        session.helper.assertValueEqual(
                heard.stream().filter(line -> line.startsWith("heard")).toList(), List.of("heard true"), "heard " + when);
        session.helper.assertTrue(heard.contains("loaded"), "the script must be loaded " + when);
    }

    // The wiki

    private static final Path PAGE = ScriptSession.REPOSITORY.resolve("wiki/packs/kubejs.md");

    /** All examples of the page are the files that the other tests run, and there is one for each event and query. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theWikiShowsTheseFiles(GameTestHelper helper) throws IOException {
        String page = Files.readString(PAGE);
        StringBuilder all = new StringBuilder();
        Set<String> examples = new TreeSet<>();
        try (Stream<Path> files = Files.list(ScriptSession.EXAMPLES)) {
            for (Path file : files.toList()) {
                String text = Files.readString(file);
                all.append(text);
                examples.add(file.getFileName() + "\n" + text);
            }
        }
        String section = page.substring(page.indexOf("## Examples"), page.indexOf("## If something is wrong"));
        Set<String> blocks = new TreeSet<>();
        Pattern.compile("File: \\[`(\\S+)`]\\S+\n\n```js\n(.*?)```", Pattern.DOTALL).matcher(section).results()
                .forEach(match -> blocks.add(match.group(1) + "\n" + match.group(2)));
        helper.assertValueEqual(blocks, examples, "examples in the wiki");
        helper.assertValueEqual(section.split("```js", -1).length - 1, examples.size(), "blocks in the wiki");
        Set<String> shown = new TreeSet<>();
        Pattern.compile("RaureifEvents\\.(\\w+)\\(").matcher(all).results().forEach(match -> shown.add(match.group(1)));
        helper.assertValueEqual(shown, new TreeSet<>(RaureifEvents.GROUP.getHandlers().keySet()), "events with an example");
        shown.clear();
        Pattern.compile("Raureif\\.(\\w+)\\(").matcher(all).results().forEach(match -> shown.add(match.group(1)));
        Set<String> queries = new TreeSet<>();
        for (var method : RaureifQueries.class.getMethods()) {
            if (method.getDeclaringClass() == RaureifQueries.class && !method.getName().equals("toString")) {
                queries.add(method.getName());
            }
        }
        helper.assertValueEqual(shown, queries, "queries with an example");
        for (String name : RaureifEvents.GROUP.getHandlers().keySet()) {
            helper.assertTrue(page.contains("| `" + name + "` |"), name + " is missing in the table of the wiki");
        }
        for (String name : queries) {
            helper.assertTrue(page.contains("| `Raureif." + name + "("), name + " is missing in the table of the wiki");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void examplesForSeasons(GameTestHelper helper) {
        try (ScriptSession session = example(helper, "seasons.js")) {
            BlockPos pos = session.at(1, 0, 1);
            ServerPlayer player = session.join(pos);
            setDate(session, "fall", 4);
            int length = ClimateApi.get().season(session.level).seasonLength();
            session.told.clear();
            session.run("raureif season set winter 1");
            helper.assertValueEqual(session.told, List.of("Winter is here, after " + length + " days of fall."), "in winter");
            session.told.clear();
            session.run("raureif season set spring 1");
            helper.assertValueEqual(
                    session.told,
                    List.of("Welcome to year " + ClimateApi.get().season(session.level).year() + "!"),
                    "on the first day of the year");
            helper.assertValueEqual(session.click(player, "minecraft:clock"), "Day 1 of " + length + " in spring", "clock");
            helper.assertValueEqual(
                    session.click(player, "minecraft:compass"),
                    "It is " + Math.round(ClimateApi.get().temperature(session.level, pos)) + " °C here",
                    "compass");
            helper.assertValueEqual(session.click(player, "minecraft:flower_pot"), "Roof: no, heat: no, cooler: no", "in the open");
            session.set(pos.above(3), Blocks.GLASS.defaultBlockState());
            session.set(pos.east(2), Blocks.MAGMA_BLOCK.defaultBlockState());
            helper.assertValueEqual(session.click(player, "minecraft:flower_pot"), "Roof: yes, heat: yes, cooler: no", "in a greenhouse");
            session.assertNoErrors("of the examples");
        }
        helper.succeed();
    }

    private static ScriptSession example(GameTestHelper helper, String name) {
        ScriptSession session = new ScriptSession(helper).writeExample(name).reload();
        session.assertNoErrors("while loading " + name);
        return session;
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void examplesForWeather(GameTestHelper helper) {
        try (ScriptSession session = example(helper, "weather.js")) {
            ServerLevel level = session.level;
            ServerPlayer player = session.join(session.at(1, 0, 1));
            session.changesWeather();
            setDate(session, "summer", 4);
            session.run("raureif event stop");
            // Test servers keep the sky as it is, and with it all thunderstorms away.
            session.run("gamerule doWeatherCycle true");
            boolean isFirstYear = ClimateApi.get().season(level).year() == 1;
            WeatherAnnouncedEvent blizzard = new WeatherAnnouncedEvent(level, info(level, WeatherEventType.BLIZZARD, 1, 2));
            NeoForge.EVENT_BUS.post(blizzard);
            helper.assertValueEqual(blizzard.isCanceled(), isFirstYear, "blizzard in the first year");
            WeatherAnnouncedEvent hail = new WeatherAnnouncedEvent(level, info(level, WeatherEventType.HAIL, 1, 2));
            NeoForge.EVENT_BUS.post(hail);
            helper.assertFalse(hail.isCanceled(), "hail in the first year");

            helper.assertValueEqual(session.click(player, "minecraft:spyglass"), "Nothing in sight", "spyglass");
            helper.assertValueEqual(session.click(player, "minecraft:heart_of_the_sea"), "", "nothing to end");
            helper.assertValueEqual(session.click(player, "minecraft:goat_horn"), "", "horn");
            helper.assertValueEqual(session.click(player, "minecraft:spyglass"), "thunderstorm, soon", "spyglass after the horn");
            helper.assertValueEqual(session.click(player, "minecraft:heart_of_the_sea"), "The sky is calm again", "end");
            helper.assertTrue(WeatherApi.get().currentEvent(level) == null, "an event after the end");
            WeatherApi.get().start(level, WeatherEventType.HAIL, false);
            session.told.clear();
            session.step(1);
            helper.assertTrue(session.told.size() == 1 && session.told.getFirst().matches("hail for \\d+ minutes"), "at the start: " + session.told);
            String forecast = session.click(player, "minecraft:echo_shard");
            helper.assertTrue(forecast.equals("A quiet day") || forecast.endsWith(" is coming"), "forecast: " + forecast);
            session.told.clear();
            NeoForge.EVENT_BUS.post(new WeatherEndedEvent(level, info(level, WeatherEventType.HEATWAVE, 5, 10), false));
            helper.assertValueEqual(session.told, List.of(), "a heatwave that was called off");
            NeoForge.EVENT_BUS.post(new WeatherEndedEvent(level, info(level, WeatherEventType.HEATWAVE, -5, 0), true));
            helper.assertValueEqual(session.told, List.of("The heat is over"), "after a heatwave");
            for (var crop : List.of(Blocks.BEETROOTS, Blocks.WHEAT)) {
                BlockPos pos = session.at(3, 0, 3);
                session.set(pos, crop.defaultBlockState());
                HailDamageCropEvent damage = new HailDamageCropEvent(level, pos, crop.defaultBlockState(), crop.defaultBlockState());
                NeoForge.EVENT_BUS.post(damage);
                helper.assertValueEqual(damage.isCanceled(), crop == Blocks.BEETROOTS, crop + " safe from hail");
            }
            session.assertNoErrors("of the examples");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void examplesForHeatAndCold(GameTestHelper helper) {
        try (ScriptSession session = example(helper, "heat-and-cold.js")) {
            ServerPlayer player = session.join(session.at(1, 0, 1));
            for (boolean hot : new boolean[] {false, true}) {
                session.told.clear();
                NeoForge.EVENT_BUS.post(new ExposureStageChangedEvent(player, ExposureStage.NOTICEABLE, ExposureStage.STRONG, hot));
                NeoForge.EVENT_BUS.post(new ExposureStageChangedEvent(player, ExposureStage.STRONG, ExposureStage.NOTICEABLE, hot));
                NeoForge.EVENT_BUS.post(new ExposureStageChangedEvent(player, ExposureStage.SEVERE, ExposureStage.STRONG, hot));
                helper.assertValueEqual(session.told, List.of(hot ? "Find some shade!" : "Find some warmth!"), "warning");
                for (boolean guest : new boolean[] {false, true}) {
                    if (guest) {
                        player.addTag("guest");
                    } else {
                        player.removeTag("guest");
                    }
                    ExposureDamageEvent damage = new ExposureDamageEvent(player, hot);
                    NeoForge.EVENT_BUS.post(damage);
                    helper.assertValueEqual(damage.isCanceled(), guest, "damage to a guest");
                }
            }
            helper.assertValueEqual(ExposureApi.get().comfortRange(player), new ComfortRange(0, 32), "without a torch");
            helper.assertValueEqual(session.click(player, "minecraft:blaze_powder"), "0%, fine from 0 to 32 °C", "powder");
            session.click(player, "minecraft:stick");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TORCH));
            helper.assertValueEqual(ExposureApi.get().comfortRange(player), new ComfortRange(-4, 32), "with a torch");
            session.assertNoErrors("of the examples");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void examplesForWater(GameTestHelper helper) {
        try (ScriptSession session = example(helper, "water.js")) {
            ServerLevel level = session.level;
            BlockPos pos = session.at(1, 0, 1);
            ServerPlayer player = session.join(pos);
            DroughtStartingEvent drought = new DroughtStartingEvent(level);
            NeoForge.EVENT_BUS.post(drought);
            helper.assertValueEqual(drought.isCanceled(), ClimateApi.get().season(level).year() == 1, "drought in the first year");
            NeoForge.EVENT_BUS.post(new DroughtEndedEvent(level, true));
            NeoForge.EVENT_BUS.post(new DroughtEndedEvent(level, false));
            helper.assertValueEqual(session.told, List.of("Rain at last!", "The drought is over"), "after droughts");
            for (var below : List.of(Blocks.STONE, Blocks.MUD)) {
                session.set(pos.above(3), below.defaultBlockState());
                NeoForge.EVENT_BUS.post(new WaterSourceFormedEvent(level, pos.above(4), false));
                helper.assertValueEqual(
                        level.getBlockState(pos.above(3)).getBlock(), below == Blocks.MUD ? Blocks.CLAY : below, "below water");
            }
            String water = session.click(player, "minecraft:nautilus_shell");
            helper.assertTrue(water.matches("\\d+ of [\\d.]+ sources"), "shell: " + water);
            session.assertNoErrors("of the examples");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void examplesForAirAndAging(GameTestHelper helper) {
        try (ScriptSession session = example(helper, "air.js").writeExample("aging.js").reload()) {
            ServerLevel level = session.level;
            session.assertNoErrors("while loading both");
            BlockPos pos = session.at(1, 0, 1);
            ServerPlayer player = session.join(pos);
            NeoForge.EVENT_BUS.post(new AirQualityChangedEvent(level, new ChunkPos(2, -1), AirQuality.SMOG, AirQuality.HEAVY_SMOG));
            NeoForge.EVENT_BUS.post(new AirQualityChangedEvent(level, new ChunkPos(2, -1), AirQuality.HEAVY_SMOG, AirQuality.SMOG));
            helper.assertValueEqual(session.told, List.of("Heavy smog near x = 32, z = -16"), "in smog");
            AcidRainStartingEvent acid = new AcidRainStartingEvent(level, new ChunkPos(0, 0));
            NeoForge.EVENT_BUS.post(acid);
            helper.assertValueEqual(acid.isCanceled(), ClimateApi.get().season(level).year() == 1, "acid rain in the first year");
            helper.assertValueEqual(session.click(player, "minecraft:phantom_membrane"), "Air: clear", "membrane");

            for (int y : new int[] {-1, 0}) {
                BlockAgingEvent aging = new BlockAgingEvent(level, new BlockPos(0, y, 0), BRICKS, MOSSY);
                NeoForge.EVENT_BUS.post(aging);
                helper.assertValueEqual(aging.isCanceled(), y < 0, "aging prevented at y = " + y);
            }
            var data = ((WithPersistentData) session.server).kjs$getPersistentData();
            int before = data.getInt("agedBlocks");
            session.later(() -> data.remove("agedBlocks"));
            NeoForge.EVENT_BUS.post(new BlockAgedEvent(level, pos, BRICKS, MOSSY));
            helper.assertValueEqual(data.getInt("agedBlocks"), before + 1, "aged blocks");
            helper.assertValueEqual(session.click(player, "minecraft:brush"), "This stays as it is", "brush in the air");
            // Not every block ages, so look for one that does.
            BlockPos.betweenClosed(pos.below(), pos.offset(11, -1, 11)).forEach(place -> session.set(place.immutable(), BRICKS));
            BlockPos aging = BlockPos.betweenClosedStream(pos.below(), pos.offset(11, -1, 11))
                    .filter(place -> AgingApi.get().next(level, place).isPresent())
                    .findFirst()
                    .orElseThrow()
                    .immutable();
            player.moveTo(aging.getX() + 0.5, aging.getY() + 1, aging.getZ() + 0.5);
            helper.assertValueEqual(
                    session.click(player, "minecraft:brush"),
                    "This turns into "
                            + BuiltInRegistries.BLOCK.getKey(AgingApi.get().next(level, aging).orElseThrow().getBlock()),
                    "brush on old bricks");
            session.assertNoErrors("of the examples");
        }
        helper.succeed();
    }
}
