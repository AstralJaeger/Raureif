package io.github.astraljaeger.raureif.wasser.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.wasser.api.DroughtStartingEvent;
import io.github.astraljaeger.raureif.wasser.example.WaterExample;
import io.github.astraljaeger.raureif.wasser.platform.BucketHint.Kind;
import io.github.astraljaeger.raureif.wasser.platform.WaterRules.Answer;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** What players see of limited water: messages, the command, advancements and texts. Also the example of the wiki. */
@GameTestHolder(WasserMod.ID)
@PrefixGameTestTemplate(false)
public final class PlayerGameTests {
    private static final String TEMPLATE = "empty";
    private static final String PREFIX = "commands.raureif_wasser.water.";

    private PlayerGameTests() {}

    /** With a player on its edge, who looks down at the first block. */
    private static BlockPos pool(WaterSession session) {
        BlockPos corner = session.at(6, -1, 6);
        session.pool(corner, corner.offset(1, 0, 1));
        return corner;
    }

    private static List<BucketHint> hints(WaterSession session, ServerPlayer player) {
        return session.sent(player).stream()
                .filter(BucketHint.class::isInstance)
                .map(BucketHint.class::cast)
                .toList();
    }

    /** A real player with real buckets. */
    @GameTest(template = TEMPLATE)
    public static void bucketsWarnBeforeAndAfterTheLastDrop(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = pool(session);
            ServerPlayer player = session.join(corner.offset(-1, 1, 0));
            session.sent(player);
            ItemStack filled = session.use(player, new ItemStack(Items.BUCKET), corner);
            helper.assertTrue(filled.is(Items.WATER_BUCKET), "the bucket is full: " + filled);
            session.flow();
            helper.assertTrue(session.isSource(corner), "it renews");
            helper.assertValueEqual(hints(session, player), List.of(), "with a lot left");

            session.use(159); // 40 of 200 are left
            session.use(player, new ItemStack(Items.BUCKET), corner);
            helper.assertValueEqual(hints(session, player), List.of(new BucketHint(Kind.LOW, 20)), "with 20 percent left");
            session.flow();
            session.use(player, new ItemStack(Items.BUCKET), corner);
            session.flow();
            helper.assertValueEqual(hints(session, player), List.of(), "only once a minute");
            int now = session.server.getTickCount();
            session.later(() -> setTickCount(session, now));
            setTickCount(session, now + BucketListener.PAUSE);
            session.use(player, new ItemStack(Items.BUCKET), corner);
            session.flow();
            helper.assertValueEqual(hints(session, player).size(), 1, "again after a minute");
            helper.assertFalse(TestAdvancements.done(player).contains("wasser last_drop"), "something is left");
        }
        for (boolean drought : new boolean[] {false, true}) {
            try (WaterSession session = new WaterSession(helper)) {
                BlockPos corner = pool(session);
                ServerPlayer player = session.join(corner.offset(-1, 1, 0));
                session.use(200);
                TestConditions.hot = drought;
                session.step(60);
                session.take(corner);
                session.flow();
                session.sent(player);
                session.use(player, new ItemStack(Items.BUCKET), corner);
                helper.assertValueEqual(
                        hints(session, player),
                        List.of(new BucketHint(drought ? Kind.DROUGHT : Kind.EMPTY, 0)),
                        "at a hole, drought " + drought);
                helper.assertTrue(TestAdvancements.done(player).contains("wasser last_drop"), "earned");
            }
        }
        helper.succeed();
    }

    /** The first of the sources around it pays, so its chunk counts. */
    @GameTest(template = TEMPLATE)
    public static void bucketsAtTheBorderOfTwoChunks(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = session.at(15, -1, 6);
            session.pool(corner, corner.offset(1, 0, 1));
            session.use(session.chunkAt(corner), 170);
            ServerPlayer player = session.join(corner.offset(-1, 1, 0));
            session.sent(player);
            double east = WaterRules.left(session.level, session.chunkAt(corner.east()));
            session.use(player, new ItemStack(Items.BUCKET), corner);
            session.flow();
            boolean eastPays = WaterRules.left(session.level, session.chunkAt(corner.east())) < east;
            helper.assertValueEqual(
                    hints(session, player),
                    eastPays ? List.of() : List.of(new BucketHint(Kind.LOW, 15)),
                    "message, the full chunk pays: " + eastPays);
        }
        helper.succeed();
    }

    private static void setTickCount(WaterSession session, int ticks) {
        ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, session.server, ticks, "tickCount");
    }

    @GameTest(template = TEMPLATE)
    public static void nobodyElseIsTold(GameTestHelper helper) {
        Map<String, Consumer<WaterSession>> reasons = Map.of(
                "setting", session -> session.override(WasserConfig.MESSAGES, false),
                "switched off", session -> session.override(WasserConfig.LIMITED, false),
                "river", session -> session.setBiome(Biomes.RIVER),
                "large lake", session -> session.override(WasserConfig.LARGE_FROM, 4),
                "smallest pool", session -> session.override(WasserConfig.SMALLEST_POOL, 4),
                "smallest pool with nothing left", session -> {
                    session.override(WasserConfig.SMALLEST_POOL, 4);
                    session.use(20);
                },
                "the game rule", session -> session.rule(GameRules.RULE_WATER_SOURCE_CONVERSION, false),
                "a pool without a floor", session -> session.set(session.at(6, -2, 6), WaterSession.AIR),
                "a puddle that never renews", session -> {
                    session.use(20);
                    session.fill(session.at(7, -1, 6), session.at(7, -1, 7), WaterSession.STONE);
                });
        reasons.forEach((name, reason) -> {
            try (WaterSession session = new WaterSession(helper)) {
                BlockPos corner = pool(session);
                ServerPlayer player = session.join(corner.offset(-1, 1, 0));
                session.use(180);
                reason.accept(session);
                session.sent(player);
                session.use(player, new ItemStack(Items.BUCKET), corner);
                helper.assertValueEqual(hints(session, player), List.of(), "with " + name);
                helper.assertFalse(TestAdvancements.done(player).contains("wasser last_drop"), "earned with " + name);
            }
        });
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = pool(session);
            session.use(200);
            FakePlayer machine = FakePlayerFactory.getMinecraft(session.level);
            machine.moveTo(corner.getX() - 0.5, corner.getY() + 1, corner.getZ() + 0.5);
            ItemStack filled = session.use(machine, new ItemStack(Items.BUCKET), corner);
            helper.assertTrue(filled.is(Items.WATER_BUCKET), "a machine can use buckets: " + filled);
            machine.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            // Some machines have a connection of their own.
            ServerPlayer automatic = session.join(corner.offset(-1, 1, 0), true);
            session.flow();
            session.sent(automatic);
            session.use(automatic, new ItemStack(Items.BUCKET), corner.south());
            helper.assertValueEqual(hints(session, automatic), List.of(), "a machine with a connection");
            helper.assertFalse(TestAdvancements.done(automatic).contains("wasser last_drop"), "nothing for machines");
            // Other items have nothing to do with it.
            ServerPlayer player = session.join(corner.offset(-1, 1, 0));
            session.sent(player);
            session.use(player, new ItemStack(Items.WATER_BUCKET), corner.south());
            session.use(player, new ItemStack(Items.STICK), corner.south());
            helper.assertValueEqual(hints(session, player), List.of(), "with other items");
        }
        helper.succeed();
    }

    // The command

    private static List<String> report(WaterSession session, BlockPos pos) {
        return session.ask(pos, "raureif water").stream()
                .map(line -> (TranslatableContents) line.getContents())
                .filter(line -> line.getKey().startsWith(PREFIX))
                .map(line -> line.getKey().substring(PREFIX.length())
                        + Stream.of(line.getArgs())
                                .map(argument -> argument instanceof Component text ? text.getString() : argument)
                                .toList())
                .toList();
    }

    @GameTest(template = TEMPLATE)
    public static void commandTellsWhatHelps(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = pool(session);
            BlockPos above = corner.above();
            assertReport(session, corner, "here[200, 200]", "refill[1, 10]");
            session.use(160);
            assertReport(session, above, "here[40, 200]", "refill[1, 10]", "advice[512]");
            TestConditions.hot = true;
            session.step(60);
            assertReport(session, above, "here[40, 200]", "drought[]", "drought.rain[]", "advice[512]");
            session.override(WasserConfig.DROUGHT_STOPS_SOURCES, true);
            assertReport(session, above, "drought.stops[]", "drought.rain[]", "advice[512]");
            session.rule(GameRules.RULE_WEATHER_CYCLE, false);
            assertReport(session, above, "drought.stops[]", "drought.heat[]", "advice[512]");
            TestConditions.protectedWater = corner;
            assertReport(session, above, "protected[]");
            session.override(WasserConfig.SMALLEST_POOL, 4);
            assertReport(session, above.east(), "smallest_pool[]");
            session.set(corner.east(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
            assertReport(session, corner.east(), "smallest_pool[]"); // in a hole
            session.set(corner.east(), WaterSession.WATER);
            // One or two sources never renew, so nobody must be told so.
            BlockPos puddle = session.at(2, -1, 2);
            session.pool(puddle, puddle.east());
            helper.assertValueEqual(report(session, puddle.above()).get(0), "drought.stops[]", "at a puddle");
            session.override(WasserConfig.LARGE_FROM, 4);
            assertReport(session, above.east(), "large[4]");
            session.setBiome(Biomes.OCEAN);
            assertReport(session, above, "endless_biome[]");
            WaterRules.setCounting(false);
            assertReport(session, above, "other_mod[]");
            WaterRules.setFlowingFluids(true);
            assertReport(session, above, "flowing_fluids[]");
            session.override(WasserConfig.LIMITED, false);
            assertReport(session, above, "switched_off[]");
        }
        try (WaterSession session = new WaterSession(helper)) {
            session.setBiome(Biomes.DESERT);
            assertReport(session, session.at(8, 0, 8), "here[50, 50]", "refill[0.25, 0.25]");
        }
        helper.succeed();
    }

    private static void assertReport(WaterSession session, BlockPos pos, String... lines) {
        session.helper.assertValueEqual(report(session, pos), List.of(lines), "answer");
    }

    // Advancements, texts and the mixin

    @GameTest(template = TEMPLATE)
    public static void advancementsAreShown(GameTestHelper helper) {
        TestAdvancements.assertShown(
                helper, WasserMod.ID, Set.of("wasser last_drop", "wasser rain_at_last"), Set.of());
        helper.succeed();
    }

    /** Every text that the code can ask for, with the same arguments in both languages. */
    @GameTest(template = TEMPLATE)
    public static void textsAreComplete(GameTestHelper helper) throws IOException {
        Set<String> needed = new TreeSet<>(Set.of(
                "condition.raureif_wasser.drought",
                "hud.raureif_wasser.drought",
                "fml.menu.mods.info.description.raureif_wasser"));
        for (Kind kind : Kind.values()) {
            needed.add(((TranslatableContents) new BucketHint(kind, 0).text().getContents()).getKey());
        }
        for (String key : List.of(
                "here", "refill", "drought", "drought.stops", "drought.rain", "drought.heat", "advice", "large", "smallest_pool", "endless_biome", "protected",
                "switched_off", "flowing_fluids", "other_mod")) {
            needed.add(PREFIX + key);
        }
        for (String advancement : List.of("last_drop", "rain_at_last")) {
            needed.add("advancements.raureif_wasser." + advancement + ".title");
            needed.add("advancements.raureif_wasser." + advancement + ".description");
        }
        Set<String> sections = Set.of("water", "drought", "messages", "display");
        for (String section : sections) {
            needed.add("raureif_wasser.configuration." + section);
        }
        for (String setting : List.of(
                "limited", "reserve", "refillPerMinute", "rainPerMinute", "largeFrom", "smallestPool", "drought.enabled",
                "dryDays", "heatConditions", "stopsNewSources", "messages.enabled", "hud", "bucketMessages")) {
            needed.add("raureif_wasser.configuration." + setting);
            needed.add("raureif_wasser.configuration." + setting + ".tooltip");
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
            helper.assertTrue(
                    texts.get("hud.raureif_wasser.drought").getAsString().length() <= 24, "too long for the HUD");
        }
        helper.succeed();
    }

    private static JsonObject texts(String language) throws IOException {
        try (InputStreamReader file = new InputStreamReader(
                PlayerGameTests.class.getResourceAsStream("/assets/raureif_wasser/lang/" + language + ".json"),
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
    @GameTest(template = TEMPLATE)
    public static void clientKeepsWhatTheServerSends(GameTestHelper helper) {
        ClientWater.clear();
        ClientWater.accept(new DroughtPayload(true));
        ClientWater.accept(new BucketHint(Kind.LOW, 5));
        helper.assertTrue(ClientWater.isDrought(), "drought");
        helper.assertValueEqual(ClientWater.takeHint(), new BucketHint(Kind.LOW, 5), "message");
        helper.assertTrue(ClientWater.takeHint() == null, "only once");
        Component text = new BucketHint(Kind.LOW, 5).text();
        helper.assertValueEqual(((TranslatableContents) text.getContents()).getArgs()[0], 5, "percent");
        ClientWater.clear();
        helper.assertFalse(ClientWater.isDrought(), "after leaving");
        helper.succeed();
    }

    /** If another mod has changed the water, Wasser must notice that it cannot count. */
    @GameTest(template = TEMPLATE)
    public static void noticesAMissingMixin(GameTestHelper helper) throws IOException {
        helper.assertTrue(SourceMixinPlugin.isInPlace(), "in the running game");
        List<String> parts = List.of("tick", "becomeSource", "spreadSource", "fillBlock");
        for (String missing : List.of("nothing", "tick", "becomeSource", "spreadSource", "fillBlock")) {
            ClassNode water = read();
            helper.assertFalse(SourceMixinPlugin.isIn(water), "in the original class");
            for (String part : parts) {
                if (!part.equals(missing)) {
                    MethodNode handler = new MethodNode();
                    handler.name = "wrapOperation$abc000$raureif_wasser$" + part;
                    water.methods.add(handler);
                }
            }
            helper.assertValueEqual(SourceMixinPlugin.isIn(water), missing.equals("nothing"), "without " + missing);
            if (missing.equals("nothing")) {
                for (MethodNode method : water.methods) {
                    for (AbstractInsnNode instruction : method.instructions) {
                        if (instruction instanceof MethodInsnNode call && call.name.equals("setBlock")) {
                            call.name = "redirect$abc000$othermod$other";
                        }
                    }
                }
                helper.assertTrue(SourceMixinPlugin.isIn(water), "if another mod has redirected the same calls");
                water.methods.stream()
                        .filter(method -> method.name.equals("spreadTo"))
                        .forEach(method -> method.instructions.clear());
                helper.assertFalse(SourceMixinPlugin.isIn(water), "if another mod has replaced a method");
            }
        }
        helper.succeed();
    }

    private static ClassNode read() throws IOException {
        ClassNode node = new ClassNode();
        try (var file = FlowingFluid.class
                .getClassLoader()
                .getResourceAsStream(FlowingFluid.class.getName().replace('.', '/') + ".class")) {
            new ClassReader(file).accept(node, 0);
        }
        return node;
    }

    @GameTest(template = TEMPLATE)
    public static void exampleOfTheWikiWorks(GameTestHelper helper) {
        try (WaterSession session = new WaterSession(helper)) {
            BlockPos corner = pool(session);
            helper.assertValueEqual(WaterExample.signal(session.level, corner), 15, "signal of a full chunk");
            helper.assertTrue(WaterExample.mayPump(session.level, corner), "it comes back");
            helper.assertFalse(WaterExample.mayPump(session.level, corner.above()), "no source can form there");
            session.use(100);
            helper.assertValueEqual(WaterExample.signal(session.level, corner), 8, "signal of half a chunk");
            session.use(100);
            helper.assertValueEqual(WaterExample.signal(session.level, corner), 0, "signal of an empty chunk");
            helper.assertFalse(WaterExample.mayPump(session.level, corner), "nothing is left");
            helper.assertTrue(session.isSource(corner), "asking changes nothing");
            helper.assertFalse(WaterExample.isWell(session.level, corner), "no well");
            session.set(corner.below(), Blocks.LODESTONE.defaultBlockState());
            helper.assertTrue(WaterExample.isWell(session.level, corner), "a well");
            WaterExample.register();
            helper.assertValueEqual(WaterRules.INSTANCE.ask(session.level, corner), Answer.FREE, "a well never runs dry");
            DroughtStartingEvent drought = new DroughtStartingEvent(session.level);
            WaterExample.onDrought(drought);
            helper.assertTrue(drought.isCanceled(), "in the first year");
        }
        helper.succeed();
    }
}
