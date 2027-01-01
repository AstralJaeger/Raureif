package io.github.astraljaeger.raureif.dunst.platform;


import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.dunst.api.AcidRainStartingEvent;
import io.github.astraljaeger.raureif.dunst.api.AirQuality;
import io.github.astraljaeger.raureif.dunst.domain.Stages;
import io.github.astraljaeger.raureif.dunst.example.AirExample;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.ServerLevelData;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What players see of the smoke: the view, messages, the command, advancements and texts. Also the example of the wiki. */
@GameTestHolder(DunstMod.ID)
@PrefixGameTestTemplate(false)
public final class PlayerGameTests {
    private static final String TEMPLATE = "empty";

    private PlayerGameTests() {}

    private static <T> List<T> sent(AirSession session, ServerPlayer player, Class<T> type) {
        return session.sent(player).stream()
                .filter(type::isInstance)
                .map(type::cast)
                .toList();
    }

    private static AirPayload air(AirSession session, int thickness, int stage) {
        return new AirPayload(session.level.dimension(), thickness, stage, false);
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void playersSeeTheAirAroundThem(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            ServerPlayer player = session.join(session.at(8, 0, 8));
            session.step(20);
            helper.assertValueEqual(sent(session, player, AirPayload.class), List.of(), "clear air needs no message");
            for (LevelChunk chunk : LoadedChunks.all(session.level)) {
                session.setSmoke(chunk, 120);
            }
            session.step(20);
            helper.assertValueEqual(
                    sent(session, player, AirPayload.class), List.of(air(session, 25, Stages.SMOG)), "smog");
            session.step(20);
            helper.assertValueEqual(sent(session, player, AirPayload.class), List.of(), "only what changes");
            for (LevelChunk chunk : LoadedChunks.all(session.level)) {
                session.setSmoke(chunk, 0);
            }
            session.step(20);
            helper.assertValueEqual(sent(session, player, AirPayload.class), List.of(air(session, 0, 0)), "clear again");
            session.setSmoke(2_000);
            session.step(20);
            helper.assertFalse(sent(session, player, AirPayload.class).isEmpty(), "smoke");
            session.override(DunstConfig.SMOKE, false);
            session.step(20);
            helper.assertValueEqual(
                    sent(session, player, AirPayload.class), List.of(air(session, 0, 0)), "after switching it off");
        }
        helper.succeed();
    }

    /** From one chunk to the next, the view changes a little with every step. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void noStepAtTheBorderOfAChunk(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.setSmoke(session.chunk(0, 0), 1_000);
            session.setSmoke(session.chunk(1, 1), 300);
            double x = session.at(0, 0, 0).getX();
            double z = session.at(0, 0, 0).getZ();
            LevelChunk own = session.chunk();
            helper.assertTrue(
                    Math.abs(AirSync.blended(session.level, own, x + 8, z + 8) - 1_000) < 0.001, "in the middle of a chunk");
            helper.assertTrue(
                    Math.abs(AirSync.blended(session.level, own, x + 16, z + 16) - 325) < 0.001, "in the middle of four chunks");
            double last = AirSync.blended(session.level, own, x - 20, z - 20);
            for (double way = -20; way < 40; way += 0.1) {
                double now = AirSync.blended(session.level, own, x + way, z + way * 0.7);
                helper.assertTrue(way == -20 || Math.abs(now - last) < 20, "at " + way + ": " + last + " to " + now);
                last = now;
            }
        }
        helper.succeed();
    }

    // The warning

    private static void setTickCount(AirSession session, int ticks) {
        ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, ticks, "tickCount");
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void playersAreWarnedBeforeAcidRain(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            int now = session.server.getTickCount();
            session.later(() -> setTickCount(session, now));
            session.override(DunstConfig.SPREAD, 0.0);
            ServerPlayer player = session.join(session.at(8, 0, 8));
            ServerPlayer elsewhere = session.join(session.at(24, 0, 8));
            ServerPlayer machine = session.join(session.at(8, 0, 8), true);
            session.setSmoke(1_500);
            session.setRain(true);
            session.step(60);
            helper.assertValueEqual(
                    sent(session, player, RainWarning.class), List.of(new RainWarning(false)), "at the start of the rain");
            helper.assertFalse(TestAdvancements.done(player).contains("dunst sour_weather"), "not acid yet");
            session.step(AcidRain.WARNING);
            List<AirPayload> air = sent(session, player, AirPayload.class);
            helper.assertTrue(air.get(air.size() - 1).acidRain(), "acid rain: " + air);
            helper.assertTrue(TestAdvancements.done(player).contains("dunst sour_weather"), "advancement");
            helper.assertValueEqual(sent(session, player, RainWarning.class), List.of(), "once per rain");
            helper.assertValueEqual(sent(session, elsewhere, RainWarning.class), List.of(), "in clear air");
            helper.assertValueEqual(sent(session, machine, RainWarning.class), List.of(), "a machine");

            // Leaving and coming back makes no difference.
            session.setSmoke(1_500);
            session.server.getPlayerList().remove(player);
            player = session.rejoin(player);
            session.step(20);
            helper.assertValueEqual(sent(session, player, RainWarning.class), List.of(), "after coming back in the same rain");

            // The next rain comes too soon after the last message, and the one after that does not.
            for (int wait : new int[] {AirSync.PAUSE - 1, AirSync.PAUSE}) {
                session.setRain(false);
                session.step(40);
                session.setSmoke(1_500);
                session.sent(player);
                setTickCount(session, now + wait);
                session.setRain(true);
                session.step(40);
                helper.assertValueEqual(
                        sent(session, player, RainWarning.class).size(), wait == AirSync.PAUSE ? 1 : 0, "after " + wait);
            }
            // Somebody who comes later hears that it is acid already.
            session.step(AcidRain.WARNING);
            session.setSmoke(1_500);
            session.sent(elsewhere);
            session.move(elsewhere, session.at(9, 0, 9));
            session.step(20);
            helper.assertValueEqual(sent(session, elsewhere, RainWarning.class), List.of(new RainWarning(true)), "late");
        }
        for (String reason : List.of("setting", "acid rain off", "event", "early event", "desert")) {
            try (AirSession session = new AirSession(helper)) {
                ServerPlayer player = session.join(session.at(8, 0, 8));
                switch (reason) {
                    case "setting" -> session.override(DunstConfig.MESSAGES, false);
                    case "acid rain off" -> session.override(DunstConfig.ACID_RAIN, false);
                    case "event" -> {
                        session.listen(AcidRainStartingEvent.class, event -> event.setCanceled(true));
                        session.setRain(true);
                        session.step(20);
                        session.pass(AcidRain.WARNING);
                    }
                    case "early event" ->
                        session.listen(AcidRainStartingEvent.class, event -> event.setCanceled(true));
                    default -> session.setBiome(Biomes.DESERT);
                }
                session.setSmoke(500);
                session.setRain(true);
                session.step(60);
                helper.assertValueEqual(sent(session, player, RainWarning.class), List.of(), "with " + reason);
            }
        }
        helper.succeed();
    }

    /** Or a server would remember everybody who was ever there. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void playersWhoHaveLeftAreForgotten(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            int now = session.server.getTickCount();
            session.later(() -> setTickCount(session, now));
            ServerPlayer first = session.join(session.at(8, 0, 8));
            session.setSmoke(1_500);
            session.setRain(true);
            session.step(60);
            helper.assertValueEqual(AirSync.INSTANCE.told.keySet(), Set.of(first.getUUID()), "told");
            session.server.getPlayerList().remove(first);
            session.setRain(false);
            session.step(40);
            session.setSmoke(1_500);
            setTickCount(session, now + AirSync.LONGEST_RAIN + 100);
            ServerPlayer second = session.join(session.at(8, 0, 8));
            session.setRain(true);
            session.step(60);
            helper.assertValueEqual(AirSync.INSTANCE.told.keySet(), Set.of(second.getUUID()), "told after an hour");
        }
        helper.succeed();
    }

    /** A rain that goes on while smoke is switched off is a new one afterwards, with its own warning. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void warnsAgainAfterSwitchingOn(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            int now = session.server.getTickCount();
            session.later(() -> setTickCount(session, now));
            ServerPlayer player = session.join(session.at(8, 0, 8));
            session.setSmoke(1_500);
            session.setRain(true);
            session.step(60);
            session.pass(AcidRain.WARNING);
            session.override(DunstConfig.SMOKE, false);
            session.step(60);
            session.override(DunstConfig.SMOKE, true);
            session.setSmoke(1_500);
            session.sent(player);
            setTickCount(session, now + AirSync.PAUSE);
            session.step(20);
            helper.assertValueEqual(
                    sent(session, player, RainWarning.class), List.of(new RainWarning(false)), "a new warning");
            helper.assertFalse(AcidRain.INSTANCE.falls(session.level, session.chunk(), session.at(8, 1, 8)), "not acid yet");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void clearAirAfterHeavySmog(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            ServerPlayer player = session.join(session.at(8, 0, 8));
            session.setSmoke(300);
            session.setSmoke(0);
            helper.assertFalse(TestAdvancements.done(player).contains("dunst breathe_again"), "smog is not enough");
            session.setSmoke(400);
            session.setSmoke(100);
            helper.assertFalse(TestAdvancements.done(player).contains("dunst breathe_again"), "still haze");
            session.setSmoke(10);
            helper.assertTrue(TestAdvancements.done(player).contains("dunst breathe_again"), "clear again");
        }
        helper.succeed();
    }

    // The command

    private static void assertReport(AirSession session, String... lines) {
        session.helper.assertValueEqual(session.report(session.at(8, 0, 8)), List.of(lines), "answer");
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void commandTellsWhatHelps(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            session.override(DunstConfig.FOREST, 1.0);
            assertReport(session, "here[clear, 0, haze, 40]");
            session.furnaces(session.at(0, 0, 0), 3);
            session.set(session.at(5, 0, 5), AirSession.lit(Blocks.CAMPFIRE));
            session.setSmoke(20);
            assertReport(session, "here[clear, 20, haze, 40]", "burning.unfiltered[4, 3.2]", "clearing[1]");
            helper.assertValueEqual(
                    session.report(session.at(8, 20, 8)),
                    List.of("here[clear, 20, haze, 40]", "clearing[1]"),
                    "answer far above, where nobody hears the furnaces");
            session.setSmoke(60);
            assertReport(session, "here[haze, 60, smog, 120]", "burning.unfiltered[4, 3.2]", "clearing[1]", "advice");
            session.setSmoke(150);
            assertReport(
                    session, "here[smog, 150, heavy_smog, 360]", "burning.unfiltered[4, 3.2]", "clearing[1]", "acid_rain[50]", "advice");
            session.setRain(true);
            session.step(20);
            session.setSmoke(900);
            assertReport(
                    session, "here.most[heavy_smog, 900]", "burning.unfiltered[4, 3.2]", "clearing[8]", "acid_rain.coming[25]", "advice");
            session.pass(AcidRain.WARNING);
            session.setSmoke(900);
            assertReport(
                    session, "here.most[heavy_smog, 900]", "burning.unfiltered[4, 3.2]", "clearing[8]", "acid_rain.falling[25]", "advice");
            session.setRain(false);
            session.step(20);
            // Another mod prevents it: nothing about acid while it rains, neither in the first minute nor later.
            session.listen(AcidRainStartingEvent.class, event -> event.setCanceled(true));
            session.setRain(true);
            session.step(20);
            for (int i = 0; i < 2; i++) {
                session.setSmoke(900);
                assertReport(session, "here.most[heavy_smog, 900]", "burning.unfiltered[4, 3.2]", "clearing[8]", "advice");
                session.pass(AcidRain.WARNING);
            }
            session.setRain(false);
            session.setBiome(Biomes.DESERT);
            session.setSmoke(150);
            assertReport(session, "here[smog, 150, heavy_smog, 360]", "burning.unfiltered[4, 3.2]", "clearing[1]", "advice");
            session.override(DunstConfig.SMOKE, false);
            assertReport(session, "switched_off");
            AirRules.setOtherMod(true);
            assertReport(session, "other_mod");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void operatorsCanChangeTheAir(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(8, 0, 8);
            session.ask(pos, 0, "raureif air set 500");
            helper.assertValueEqual(session.smoke(), 0.0, "players cannot");
            session.ask(pos, 2, "raureif air set 500");
            helper.assertValueEqual(session.smoke(), 500.0, "operators can");
            session.ask(pos, 2, "raureif air set 0");
            helper.assertValueEqual(session.smoke(), 0.0, "clean again");
            session.set(session.at(1, 0, 1), Blocks.HOPPER.defaultBlockState());
            helper.assertValueEqual(sources(session, pos), List.of("sources.none"), "nothing runs");
            session.furnaces(session.at(3, 0, 1), 2);
            helper.assertValueEqual(sources(session, pos), List.of("sources.none"), "known ones are not listed");
            // Any block with such a state would do.
            session.set(session.at(5, 0, 1), AirSession.lit(Blocks.CAMPFIRE));
            var rules = Burning.rules;
            session.later(() -> Burning.rules = rules);
            Burning.rules = Map.of();
            helper.assertValueEqual(
                    sources(session, pos),
                    List.of("sources", "sources.entry[1, minecraft:campfire[lit=true]]"),
                    "without an entry");
        }
        helper.succeed();
    }

    private static List<String> sources(AirSession session, BlockPos pos) {
        return session.ask(pos, 2, "raureif air sources").stream()
                .map(line -> AirSession.shorten(line, "commands.raureif_dunst.air."))
                .toList();
    }

    // Texts and the client

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void advancementsAreShown(GameTestHelper helper) {
        TestAdvancements.assertShown(
                helper, DunstMod.ID, Set.of("dunst sour_weather", "dunst breathe_again"), Set.of());
        helper.succeed();
    }

    /** Every text that the code can ask for, with the same arguments in both languages. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        Set<String> needed = new TreeSet<>(Set.of(
                "modifier.raureif_dunst.smoke", "commands.raureif.help.air", "fml.menu.mods.info.description.raureif_dunst"));
        for (AirQuality air : AirQuality.values()) {
            needed.add("air.raureif_dunst." + air.name().toLowerCase(Locale.ROOT));
        }
        for (String line : List.of("smog", "heavy_smog", "acid_rain")) {
            needed.add("hud.raureif_dunst." + line);
        }
        for (boolean falling : new boolean[] {false, true}) {
            needed.add(AirSession.shorten(new RainWarning(falling).text(), ""));
        }
        for (String key : List.of(
                "here", "here.most", "burning", "burning.unfiltered", "clearing", "acid_rain", "acid_rain.coming", "acid_rain.falling", "frost", "advice",
                "set", "sources", "sources.entry", "sources.none", "switched_off", "other_mod", "no_sky")) {
            needed.add("commands.raureif_dunst.air." + key);
        }
        for (String advancement : List.of("sour_weather", "breathe_again")) {
            needed.add("advancements.raureif_dunst." + advancement + ".title");
            needed.add("advancements.raureif_dunst." + advancement + ".description");
        }
        for (String section : List.of("smoke", "clearing", "acidRain", "frost", "messages", "display")) {
            needed.add("raureif_dunst.configuration." + section);
        }
        for (String setting : List.of(
                "smoke.enabled", "amount", "spreadPercent", "ignoredMods", "hazeFrom", "smogFrom", "heavySmogFrom", "dryPercent", "coldPercent",
                "rainPercent", "snowPercent", "forestFactor", "acidRain.enabled", "growthInSmog", "growthInHeavySmog", "smokeProtects",
                "conditions", "messages.enabled", "haze", "hud", "rainWarning")) {
            needed.add("raureif_dunst.configuration." + setting);
            needed.add("raureif_dunst.configuration." + setting + ".tooltip");
        }
        JsonObject english = texts("en_us");
        Pattern argument = Pattern.compile("%(\\d\\$)?s|%%|%");
        for (String language : List.of("en_us", "de_de")) {
            JsonObject texts = texts(language);
            helper.assertValueEqual(new TreeSet<>(texts.keySet()), needed, "texts in " + language);
            texts.entrySet().forEach(text -> helper.assertValueEqual(
                    arguments(argument, text.getValue().getAsString()),
                    arguments(argument, english.get(text.getKey()).getAsString()),
                    "arguments of " + text.getKey() + " in " + language));
            for (String line : List.of("smog", "heavy_smog", "acid_rain")) {
                helper.assertTrue(texts.get("hud.raureif_dunst." + line).getAsString().length() <= 24, "too long for the HUD");
            }
        }
        helper.succeed();
    }

    private static JsonObject texts(String language) throws IOException {
        try (InputStreamReader file = new InputStreamReader(
                PlayerGameTests.class.getResourceAsStream("/assets/raureif_dunst/lang/" + language + ".json"),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(file).getAsJsonObject();
        }
    }

    private static Set<String> arguments(Pattern pattern, String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    /** The client shows each message once, and forgets everything when it leaves. */
    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void clientKeepsWhatTheServerSends(GameTestHelper helper) {
        ClientAir.clear();
        AirPayload smog = new AirPayload(Level.OVERWORLD, 40, Stages.SMOG, true);
        ClientAir.accept(smog);
        ClientAir.accept(new RainWarning(true));
        helper.assertValueEqual(ClientAir.air(Level.OVERWORLD), smog, "air");
        helper.assertTrue(ClientAir.air(Level.NETHER) == null, "nothing of it after travelling");
        helper.assertValueEqual(ClientAir.takeWarning(), new RainWarning(true), "message");
        helper.assertTrue(ClientAir.takeWarning() == null, "only once");
        ClientAir.accept(new RainWarning(false));
        ClientAir.clear();
        helper.assertTrue(ClientAir.air(Level.OVERWORLD) == null, "after leaving");
        helper.assertTrue(ClientAir.takeWarning() == null, "no old message");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = AirSession.BATCH)
    public static void exampleOfTheWikiWorks(GameTestHelper helper) {
        try (AirSession session = new AirSession(helper)) {
            BlockPos pos = session.at(3, 0, 3);
            helper.assertFalse(AirExample.isSmoggy(session.level, pos), "clear air");
            session.setSmoke(200);
            helper.assertTrue(AirExample.isSmoggy(session.level, pos), "smog");
            session.setSmoke(0);
            var data = (ServerLevelData) session.level.getLevelData();
            long time = data.getGameTime();
            session.later(() -> data.setGameTime(time));
            data.setGameTime(2_400);
            AirExample.tickGenerator(session.level, pos, false);
            helper.assertValueEqual(session.smoke(), 0.0, "a generator that stands still");
            AirExample.tickGenerator(session.level, pos, true);
            helper.assertValueEqual(session.smoke(), 2.0, "a generator that runs");
            data.setGameTime(2_401);
            AirExample.tickGenerator(session.level, pos, true);
            helper.assertValueEqual(session.smoke(), 2.0, "once a minute");
            session.set(pos.above(), Blocks.WHITE_WOOL.defaultBlockState());
            Filters filters = AirRules.INSTANCE.filters;
            session.later(() -> AirRules.INSTANCE.filters = filters);
            AirRules.INSTANCE.filters = new Filters();
            AirExample.register();
            session.set(pos, AirSession.lit(Blocks.FURNACE));
            helper.assertValueEqual(
                    Burning.smoke(session.level, session.chunk(), AirRules.INSTANCE.filters), 0.25, "through the filter");
            AcidRainStartingEvent rain = new AcidRainStartingEvent(session.level, session.chunk);
            AirExample.onAcidRain(rain);
            helper.assertTrue(rain.isCanceled(), "in the first year");
        }
        helper.succeed();
    }
}
