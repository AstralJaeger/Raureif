package io.github.astraljaeger.raureif.wetter.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome.Precipitation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Each test runs within one tick and undoes its changes through {@link Session}. */
@GameTestHolder(WetterMod.ID)
@PrefixGameTestTemplate(false)
public final class SnowfallGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "snowfall";

    private SnowfallGameTests() {}

    /** The biome no longer matters, as long as it has rain or snow at all. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void temperatureDecidesNotTheBiome(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            for (ResourceKey<Biome> biome : List.of(Biomes.PLAINS, Biomes.SNOWY_PLAINS, Biomes.JUNGLE)) {
                session.setBiome(biome);
                for (float temperature : new float[] {-30, -0.1f}) {
                    session.setTemperature(temperature);
                    session.assertFalls(Precipitation.SNOW, biome.location().getPath() + " at " + temperature);
                }
                for (float temperature : new float[] {0.1f, 30}) {
                    session.setTemperature(temperature);
                    session.assertFalls(Precipitation.RAIN, biome.location().getPath() + " at " + temperature);
                }
            }
            session.setBiome(Biomes.DESERT);
            for (float temperature : new float[] {-30, 30}) {
                session.setTemperature(temperature);
                session.assertFalls(Precipitation.NONE, "desert at " + temperature);
            }
        }
        helper.succeed();
    }

    /** With real temperatures, as in the table of the wiki. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void seasonHeightAndNightCount(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            session.setBiome(Biomes.PLAINS);
            session.assertDays("plains", "winter", 6, 31, "fall", 28, "spring", 9);
            session.setBiome(Biomes.TAIGA);
            session.assertDays("taiga", "fall", 19, 18, "fall", 8, "spring", 29);
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.assertDays("snowy plains", "fall", 10, 27, "summer", 32, "summer", 5);

            // At y = 150 it is 4.4 degrees colder.
            session.setBiome(Biomes.PLAINS);
            session.setDate("spring", 5);
            session.assertFalls(Precipitation.RAIN, "plains below");
            session.override(KernCalendar.setting("climate.altitudeCooling"), true);
            session.assertFalls(Precipitation.SNOW, "plains high up");
        }
        helper.succeed();
    }

    /** Such as a frost or a blizzard, and conditions of other mods. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void coldEventTurnsRainToSnow(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.override(KernCalendar.setting("climate.altitudeCooling"), false);
            session.setBiome(Biomes.PLAINS);
            session.setDate("spring", 10); // about 6 degrees
            session.assertFalls(Precipitation.RAIN, "before");
            session.setEvent(-8f);
            session.assertFalls(Precipitation.SNOW, "during the event");
            session.setEvent(null);
            session.assertFalls(Precipitation.RAIN, "afterwards");
        }
        helper.succeed();
    }

    /** Also from vanilla, whose answer then comes back at once. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void switchedOffMeansVanilla(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.override(WetterConfig.SNOW, false);
            session.setBiome(Biomes.PLAINS);
            session.setTemperature(-30);
            session.assertFalls(Precipitation.RAIN, "plains at -30");
            session.setBiome(Biomes.SNOWY_PLAINS);
            session.setTemperature(30);
            session.assertFalls(Precipitation.SNOW, "snowy plains at 30");
            session.override(WetterConfig.SNOW, true);
            session.assertFalls(Precipitation.RAIN, "snowy plains at 30, switched on again");
            // Snow that the server still remembers counts no longer.
            session.setBiome(Biomes.PLAINS);
            session.setTemperature(-30);
            helper.assertFalse(session.level.isRainingAt(session.pos.above()), "plains at -30");
            helper.assertTrue(Snowfall.isKnownToSnow(session.level, session.pos.above()), "the answer is known");
            session.override(WetterConfig.SNOW, false);
            helper.assertTrue(session.level.isRainingAt(session.pos.above()), "plains at -30, right after switching off");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void otherDimensionsAndClearBiomesKeepVanilla(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            session.setTemperature(-30);
            for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) {
                ServerLevel level = session.server.getLevel(dimension);
                for (Precipitation vanilla : Precipitation.values()) {
                    helper.assertValueEqual(
                            Snowfall.rainOrSnow(level, session.pos, vanilla), vanilla, "in " + dimension.location());
                }
            }
            helper.assertValueEqual(
                    Snowfall.rainOrSnow(session.level, session.pos, Precipitation.NONE), Precipitation.NONE, "no rain");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingChangesWhileRaureifIsOff(GameTestHelper helper) {
        ClimateApi switchedOff = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("isActive")) {
                        return false;
                    }
                    throw new AssertionError("must not be called while Raureif is off: " + method);
                });
        try (Session session = new Session(helper)) {
            session.setTemperature(-30);
            Player player = session.join(true);
            Snowfall off = new Snowfall(switchedOff);
            helper.assertValueEqual(
                    off.change(session.level, session.pos, Precipitation.RAIN), Precipitation.RAIN, "rain while off");
            off.onServerTick(new ServerTickEvent.Post(() -> true, session.server));
            helper.assertValueEqual(player.receive(), List.of(), "messages while off");
            // The same with the real climate, to prove that the checks above can fail.
            helper.assertValueEqual(
                    Snowfall.INSTANCE.change(session.level, session.pos, Precipitation.RAIN), Precipitation.SNOW, "on");
            session.tick(1);
            helper.assertValueEqual(player.receive(), List.of("minecraft:overworld on"), "messages while on");
        }
        helper.succeed();
    }

    /** A modifier such as "rain makes it colder" asks for rain itself. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void modifierThatDependsOnRainDoesNotAskForEver(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Snowfall[] snowfall = new Snowfall[1];
            List<Precipitation> asked = new ArrayList<>();
            ClimateApi climate = (ClimateApi) Proxy.newProxyInstance(
                    ClimateApi.class.getClassLoader(),
                    new Class<?>[] {ClimateApi.class},
                    (proxy, method, arguments) -> switch (method.getName()) {
                        case "isActive", "hasSeasons" -> true;
                        case "temperature" -> {
                            asked.add(snowfall[0].change(session.level, session.pos, Precipitation.RAIN));
                            if (asked.size() == 2) {
                                throw new IllegalStateException("a broken modifier");
                            }
                            yield -5f;
                        }
                        default -> throw new AssertionError(method);
                    });
            snowfall[0] = new Snowfall(climate);
            helper.assertValueEqual(
                    snowfall[0].change(session.level, session.pos, Precipitation.RAIN), Precipitation.SNOW, "result");
            helper.assertValueEqual(asked, List.of(Precipitation.RAIN), "what the modifier was told");
            // An error must not leave it in the state of asking.
            try {
                snowfall[0].change(session.level, session.pos, Precipitation.RAIN);
                helper.fail("the error must not be swallowed");
            } catch (IllegalStateException expected) {
                helper.assertValueEqual(
                        snowfall[0].change(session.level, session.pos, Precipitation.RAIN),
                        Precipitation.SNOW,
                        "after an error");
            }
        }
        helper.succeed();
    }

    /** The game asks twice per tick for each creature under the open sky. A change of the weather counts at once. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void creaturesDoNotAskAgainAndAgain(GameTestHelper helper) {
        int[] asked = new int[1];
        Object[] now = {-5f, Set.of(), false, 0L};
        ClimateApi climate = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(),
                new Class<?>[] {ClimateApi.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "isActive", "hasSeasons" -> true;
                    case "temperature" -> {
                        asked[0]++;
                        // Neighbours are different, so that no answer can be that of another place.
                        yield (float) now[0] * (((BlockPos) arguments[1]).getX() % 2 == 0 ? 1 : -1);
                    }
                    case "conditions" -> now[1];
                    case "isNight" -> now[2];
                    case "calendarTime" -> now[3];
                    default -> throw new AssertionError(method);
                });
        try (Session session = new Session(helper)) {
            Snowfall snowfall = new Snowfall(climate);
            ServerTickEvent.Post tick = new ServerTickEvent.Post(() -> true, session.server);
            List<BlockPos> places = new ArrayList<>();
            for (int i = 0; i < 1_000; i++) {
                places.add(session.pos.offset(i % 40 * 3, i % 2, i / 40 * 3));
            }
            Runnable all = () -> places.forEach(place -> helper.assertValueEqual(
                    snowfall.remembered(session.level, place, Precipitation.RAIN),
                    (float) now[0] <= 0 == (place.getX() % 2 == 0) ? Precipitation.SNOW : Precipitation.RAIN,
                    "at " + place));
            all.run();
            helper.assertValueEqual(asked[0], 1_000, "questions for new places");
            asked[0] = 0;
            for (int i = 0; i < 10; i++) {
                now[3] = (long) now[3] + 1;
                snowfall.onServerTick(tick);
                all.run();
            }
            helper.assertTrue(asked[0] < 1_500, "questions in 10 more ticks: " + asked[0]);
            // A night, a condition, a new date
            List<Object[]> changes = List.of(
                    new Object[] {3f, Set.of(), true, 11L},
                    new Object[] {-3f, Set.of(Blizzard.ID), true, 12L},
                    new Object[] {4f, Set.of(), true, 13L},
                    new Object[] {-4f, Set.of(), true, 90_000L});
            for (Object[] change : changes) {
                System.arraycopy(change, 0, now, 0, 4);
                snowfall.onServerTick(tick);
                all.run();
            }
            // More than there is room for in the slots that they share
            List<BlockPos> crowd = new ArrayList<>();
            int slot = Snowfall.Answers.slot(session.pos.asLong());
            for (BlockPos other = session.pos; crowd.size() < 3 * Snowfall.Answers.WAYS; other = other.east()) {
                if (Snowfall.Answers.slot(other.asLong()) == slot) {
                    crowd.add(other);
                }
            }
            // Something that nobody tells of, such as another biome
            long time = session.level.getGameTime();
            ServerLevelData data = (ServerLevelData) session.level.getLevelData();
            try {
                now[0] = 7f;
                data.setGameTime(time + 20);
                all.run();
                now[0] = -7f;
                data.setGameTime(time);
                all.run();
                // The same for the second of two neighbours in the slots. Its new answer must replace the old one.
                now[3] = 200_000L;
                snowfall.onServerTick(tick);
                places.clear();
                places.addAll(crowd.subList(0, 2));
                all.run();
                places.remove(0);
                data.setGameTime(time + 20);
                all.run();
                now[0] = 7f;
                data.setGameTime(time);
                all.run();
            } finally {
                data.setGameTime(time);
            }
            // What the first of the two mixins gets, which ends the question where it snows.
            BlockPos warm = session.pos.east(session.pos.getX() % 2 == 0 ? 1 : 0);
            BlockPos cold = warm.east();
            now[0] = -5f;
            now[3] = 250_000L;
            snowfall.onServerTick(tick);
            for (BlockPos place : List.of(warm, cold, warm)) {
                snowfall.remembered(session.level, place, Precipitation.RAIN);
                helper.assertFalse(snowfall.remembersSnow(session.level, warm), "rain at " + warm);
            }
            helper.assertTrue(snowfall.remembersSnow(session.level, cold), "snow at " + cold);
            try {
                data.setGameTime(time + 19);
                snowfall.remembered(session.level, warm, Precipitation.RAIN);
                helper.assertTrue(snowfall.remembersSnow(session.level, cold), "snow just before its answer is too old");
                data.setGameTime(time + 20);
                helper.assertFalse(snowfall.remembersSnow(session.level, cold), "snow after its answer is too old");
            } finally {
                data.setGameTime(time);
            }
            now[3] = 300_000L;
            snowfall.onServerTick(tick);
            places.clear();
            places.addAll(crowd);
            for (int i = 0; i < 3; i++) {
                all.run();
            }
            // As many as 1,000 creatures ask for. Hardly any may push each other out.
            places.clear();
            RandomSource random = RandomSource.create(8);
            for (int i = 0; i < 1_000; i++) {
                BlockPos creature = session.pos.offset(
                        i % 10 * 3_000 + random.nextInt(24), random.nextInt(4), 5_000 + random.nextInt(24));
                places.add(creature);
                places.add(creature.above());
            }
            all.run();
            asked[0] = 0;
            all.run();
            helper.assertTrue(asked[0] < 100, "questions asked again: " + asked[0]);
            helper.assertValueEqual(
                    snowfall.remembered(session.level, session.pos, Precipitation.NONE), Precipitation.NONE, "no rain");
        }
        helper.succeed();
    }

    /** One message where snow follows the temperature, and nothing where the client shows vanilla anyway. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void clientsAreToldOnlyWhatChanges(GameTestHelper helper) {
        try (Session session = new Session(helper)) {
            Player without = session.join(false);
            Player player = session.join(true);
            session.tick(1);
            session.assertReceived(player, "on join", "minecraft:overworld on");
            session.tick(1_000);
            session.assertReceived(player, "without a change");
            player.travel(Level.NETHER);
            session.tick(10);
            session.assertReceived(player, "in the Nether");
            player.travel(Level.OVERWORLD);
            session.tick(10);
            session.assertReceived(player, "back in the Overworld, which the client still knows");
            player.respawn();
            session.tick(10);
            session.assertReceived(player, "after a respawn");

            session.override(WetterConfig.SNOW, false);
            session.tick(10);
            session.assertReceived(player, "after switching off", "minecraft:overworld off");
            Player late = session.join(true);
            session.tick(10);
            session.assertReceived(late, "on join while switched off");
            session.override(WetterConfig.SNOW, true);
            session.tick(10);
            session.assertReceived(player, "after switching on", "minecraft:overworld on");
            session.assertReceived(late, "after switching on", "minecraft:overworld on");
            session.assertReceived(without, "without a channel");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void clientRemembersWhereItSnows(GameTestHelper helper) {
        ServerLevel overworld = helper.getLevel();
        ServerLevel nether = overworld.getServer().getLevel(Level.NETHER);
        try {
            ClientSnow.clear();
            helper.assertFalse(ClientSnow.isByTemperature(overworld), "before the first message");
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            SnowPayload.STREAM_CODEC.encode(buffer, new SnowPayload(Level.OVERWORLD, true));
            ClientSnow.accept(SnowPayload.STREAM_CODEC.decode(buffer));
            helper.assertValueEqual(buffer.readableBytes(), 0, "bytes left");
            helper.assertTrue(ClientSnow.isByTemperature(overworld), "in the Overworld");
            helper.assertFalse(ClientSnow.isByTemperature(nether), "in the Nether");
            ClientSnow.accept(new SnowPayload(Level.OVERWORLD, false));
            helper.assertFalse(ClientSnow.isByTemperature(overworld), "after switching off");
        } finally {
            ClientSnow.clear();
        }
        helper.succeed();
    }

    /** The screen mixes rain and snow close to the limit. The rules of the game must not, or they differ from the server. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void onlyTheScreenMixesRainAndSnow(GameTestHelper helper) {
        float[] temperature = new float[1];
        ClimateApi climate = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("clientTemperature")) {
                        return temperature[0];
                    }
                    throw new AssertionError("must not be called on a client: " + method);
                });
        try {
            ClientSnow.clear();
            temperature[0] = -20;
            for (Precipitation answer : Precipitation.values()) {
                assertOnClient(helper, climate, answer, EnumSet.of(answer), answer, "before the first message");
            }
            ClientSnow.accept(new SnowPayload(Level.OVERWORLD, true));
            for (Precipitation answer : List.of(Precipitation.RAIN, Precipitation.SNOW)) {
                EnumSet<Precipitation> both = EnumSet.of(Precipitation.RAIN, Precipitation.SNOW);
                temperature[0] = -20;
                assertOnClient(helper, climate, answer, EnumSet.of(Precipitation.SNOW), Precipitation.SNOW, "at -20");
                temperature[0] = -0.25f;
                assertOnClient(helper, climate, answer, both, Precipitation.SNOW, "at -0.25");
                temperature[0] = 0.25f;
                assertOnClient(helper, climate, answer, both, Precipitation.RAIN, "at 0.25");
                temperature[0] = 20;
                assertOnClient(helper, climate, answer, EnumSet.of(Precipitation.RAIN), Precipitation.RAIN, "at 20");
                temperature[0] = Float.NaN;
                assertOnClient(helper, climate, answer, EnumSet.of(answer), answer, "while it is unknown");
            }
            temperature[0] = -20;
            assertOnClient(
                    helper, climate, Precipitation.NONE, EnumSet.of(Precipitation.NONE), Precipitation.NONE, "in a desert");
        } finally {
            ClientSnow.clear();
        }
        helper.succeed();
    }

    /**
     * Kern tells a client only how cold it is at the player. In a desert, that is without the cold of a blizzard, but there
     * can be plains in sight.
     */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void playerInADesertSeesSnowBehindTheBorder(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        float[] temperature = {5};
        ClimateApi climate = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("clientTemperature")) {
                        return temperature[0];
                    }
                    throw new AssertionError("must not be called on a client: " + method);
                });
        try (Session session = new Session(helper)) {
            ClientSnow.clear();
            ClientSnow.accept(new SnowPayload(Level.OVERWORLD, true));
            session.setBiome(Biomes.DESERT);
            for (int tick = 0; tick < 300; tick++) {
                ClientSnow.tick(level, session.pos, false);
            }
            assertBehindTheBorder(helper, climate, Precipitation.RAIN, "without a blizzard");
            // It reaches 0 degrees after half of the 9 seconds, as if Kern had told of the cold.
            for (int tick = 1; tick <= 180; tick++) {
                ClientSnow.tick(level, session.pos, true);
                if (Math.abs(tick - 90) > 1) {
                    assertBehindTheBorder(
                            helper, climate, tick > 90 ? Precipitation.SNOW : Precipitation.RAIN, "after " + tick);
                }
            }
            // On the way into the plains, Kern takes over just as slowly, so nothing changes on the screen.
            session.setBiome(Biomes.PLAINS);
            for (int tick = 1; tick <= 300; tick++) {
                ClientSnow.tick(level, session.pos, true);
                temperature[0] = 5 - Math.min(10f, tick * 10f / 180);
                assertBehindTheBorder(helper, climate, Precipitation.SNOW, "in the plains after " + tick);
            }
            temperature[0] = -4.9f;
            assertBehindTheBorder(helper, climate, Precipitation.SNOW, "in the plains");
            temperature[0] = 0.1f;
            assertBehindTheBorder(helper, climate, Precipitation.RAIN, "nothing is left of it");

            // Back and forth, with the temperature that Kern tells: 9 degrees in the desert and -1 in the plains.
            float kern = -1;
            for (int stay : new int[] {90, 60, 200, 30, 170, 1, 300}) {
                boolean desert = level.getBiome(session.pos).is(Biomes.PLAINS);
                session.setBiome(desert ? Biomes.DESERT : Biomes.PLAINS);
                for (int tick = 0; tick < stay; tick++) {
                    ClientSnow.tick(level, session.pos, true);
                    kern += tick < 180 ? ((desert ? 9 : -1) - kern) / (180 - tick) : 0;
                    temperature[0] = kern + 0.99f;
                    assertBehindTheBorder(helper, climate, Precipitation.SNOW, "back and forth, just below 0");
                    temperature[0] = kern + 1.01f;
                    assertBehindTheBorder(helper, climate, Precipitation.RAIN, "back and forth, just above 0");
                }
            }

            session.setBiome(Biomes.DESERT);
            temperature[0] = 5;
            ClientSnow.clear();
            ClientSnow.accept(new SnowPayload(Level.OVERWORLD, true));
            ClientSnow.tick(level, session.pos, true);
            assertBehindTheBorder(helper, climate, Precipitation.SNOW, "at once in a new world");
            ClientSnow.tick(level.getServer().getLevel(Level.NETHER), session.pos, false);
            assertBehindTheBorder(helper, climate, Precipitation.RAIN, "at once in another dimension");
            ClientSnow.tick(level, session.pos, true);
            ClientSnow.clear();
            ClientSnow.accept(new SnowPayload(Level.OVERWORLD, true));
            assertBehindTheBorder(helper, climate, Precipitation.RAIN, "in another world");
        } finally {
            ClientSnow.clear();
        }
        helper.succeed();
    }

    private static void assertBehindTheBorder(
            GameTestHelper helper, ClimateApi climate, Precipitation expected, String when) {
        helper.assertValueEqual(
                ClientSnow.inRules(climate, helper.getLevel(), BlockPos.ZERO, Precipitation.SNOW), expected, when);
    }

    /** Looks at 400 columns, because the mix depends on the place. */
    private static void assertOnClient(
            GameTestHelper helper,
            ClimateApi climate,
            Precipitation vanilla,
            EnumSet<Precipitation> onScreen,
            Precipitation inRules,
            String when) {
        EnumSet<Precipitation> shown = EnumSet.noneOf(Precipitation.class);
        EnumSet<Precipitation> counting = EnumSet.noneOf(Precipitation.class);
        for (BlockPos pos : BlockPos.betweenClosed(0, 70, 0, 19, 70, 19)) {
            Precipitation screen = ClientSnow.onScreen(climate, helper.getLevel(), pos, vanilla);
            shown.add(screen);
            // The game asks the biome first, whose answer is the one for the screen already.
            counting.add(ClientSnow.inRules(climate, helper.getLevel(), pos, screen));
        }
        helper.assertValueEqual(shown, onScreen, vanilla + " on the screen " + when);
        helper.assertValueEqual(counting, EnumSet.of(inRules), vanilla + " in the rules " + when);
    }

    /** If a mixin is missing, none must have an effect, or the screen would differ from the rules of the game. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void allMixinsAreInPlaceOrNone(GameTestHelper helper) {
        helper.assertTrue(SnowMixinPlugin.isInPlace(), "mixins of the server");
        EnumSet<SnowMixinPlugin.Place> all = EnumSet.allOf(SnowMixinPlugin.Place.class);
        EnumSet<SnowMixinPlugin.Place> server = EnumSet.of(SnowMixinPlugin.Place.RAIN, SnowMixinPlugin.Place.CAULDRON);
        helper.assertValueEqual(SnowMixinPlugin.missing(all, Dist.CLIENT), List.of(), "client with all");
        helper.assertValueEqual(SnowMixinPlugin.missing(server, Dist.DEDICATED_SERVER), List.of(), "server with all");
        helper.assertValueEqual(
                SnowMixinPlugin.missing(server, Dist.CLIENT), List.of("Biome.getPrecipitationAt"), "client");
        helper.assertValueEqual(
                SnowMixinPlugin.missing(EnumSet.of(SnowMixinPlugin.Place.CAULDRON), Dist.DEDICATED_SERVER),
                List.of("Level.isRainingAt"),
                "server without rain");
        helper.assertValueEqual(
                SnowMixinPlugin.missing(EnumSet.of(SnowMixinPlugin.Place.RAIN), Dist.DEDICATED_SERVER),
                List.of("ServerLevel.tickPrecipitation"),
                "server without cauldrons");
        helper.succeed();
    }

    /**
     * The mixin for the screen cannot run on a server. But it must be listed for clients only, and the renderer of the
     * game must still ask the method that it changes.
     */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void screenMixinFitsTheGame(GameTestHelper helper) throws IOException {
        JsonObject config;
        try (InputStreamReader reader = new InputStreamReader(
                WetterMod.class.getResourceAsStream("/raureif_wetter.snow.mixins.json"), StandardCharsets.UTF_8)) {
            config = JsonParser.parseReader(reader).getAsJsonObject();
        }
        helper.assertFalse(config.get("required").getAsBoolean(), "the game must start without the mixins");
        helper.assertValueEqual(
                config.getAsJsonObject("injectors").get("defaultRequire").getAsInt(), 0, "required places");
        helper.assertValueEqual(
                config.getAsJsonArray("mixins").toString(), "[\"LevelMixin\",\"ServerLevelMixin\"]", "everywhere");
        helper.assertValueEqual(
                config.getAsJsonArray("client").toString(), "[\"client.BiomeMixin\"]", "only on clients");
        helper.assertValueEqual(
                callers("net/minecraft/client/renderer/LevelRenderer"),
                List.of("renderSnowAndRain", "tickRain"),
                "methods of the renderer that ask");
        helper.succeed();
    }

    /** Reads the file only, because a server must not load the class. */
    private static List<String> callers(String name) throws IOException {
        ClassNode node = new ClassNode();
        try (InputStream file = MinecraftServer.class.getClassLoader().getResourceAsStream(name + ".class")) {
            new ClassReader(file).accept(node, 0);
        }
        List<String> callers = new ArrayList<>();
        for (MethodNode method : node.methods) {
            for (var instruction : method.instructions) {
                if (instruction instanceof MethodInsnNode call && call.name.equals("getPrecipitationAt")) {
                    callers.add(method.name);
                }
            }
        }
        return callers.stream().sorted().toList();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void allTextsExist(GameTestHelper helper) throws IOException {
        String setting = "raureif_wetter.configuration.snow";
        helper.assertTrue(WetterConfig.SNOW.getDefault(), "snow by temperature must be on by default");
        helper.assertValueEqual(
                ((ModConfigSpec.ValueSpec) WetterConfig.SPEC.getSpec().get("snow.enabled")).getTranslationKey(),
                setting + ".enabled",
                "text of the setting");
        for (String language : List.of("en_us", "de_de")) {
            try (InputStreamReader reader = new InputStreamReader(
                    WetterMod.class.getResourceAsStream("/assets/raureif_wetter/lang/" + language + ".json"),
                    StandardCharsets.UTF_8)) {
                JsonObject texts = JsonParser.parseReader(reader).getAsJsonObject();
                for (String key : List.of(setting, setting + ".enabled", setting + ".enabled.tooltip")) {
                    helper.assertTrue(texts.has(key), key + " in " + language);
                }
            }
        }
        helper.succeed();
    }

    private static final class Player {
        private final GameTestHelper helper;
        private final EmbeddedChannel channel;
        private final ServerGamePacketListenerImpl connection;

        Player(GameTestHelper helper, EmbeddedChannel channel, ServerGamePacketListenerImpl connection) {
            this.helper = helper;
            this.channel = channel;
            this.connection = connection;
        }

        List<String> receive() {
            List<String> received = new ArrayList<>();
            for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
                if (message instanceof ClientboundCustomPayloadPacket packet
                        && packet.payload() instanceof SnowPayload payload) {
                    received.add(payload.dimension().location() + (payload.byTemperature() ? " on" : " off"));
                }
            }
            return received;
        }

        void travel(ResourceKey<Level> dimension) {
            ServerLevel level = connection.player.getServer().getLevel(dimension);
            connection.player.changeDimension(new DimensionTransition(
                    level, new Vec3(0, 100, 0), Vec3.ZERO, 0f, 0f, DimensionTransition.DO_NOTHING));
            helper.assertTrue(connection.player.level() == level, "must be in " + dimension.location());
        }

        void respawn() {
            ServerPlayer before = connection.player;
            connection.player = before.getServer()
                    .getPlayerList()
                    .respawn(before, false, Entity.RemovalReason.KILLED);
            helper.assertTrue(connection.player != before, "respawn must create a new player");
        }
    }

    /** A place high under the open sky at noon, in the rain, with default settings and 36 days per season. */
    private static final class Session implements AutoCloseable {
        private static final List<String> SEASONS = List.of("spring", "summer", "fall", "winter");
        private static final int LENGTH = 36;

        /** Nothing around it is updated. */
        private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerLevel level;
        private final BlockPos pos;
        private final Deque<Runnable> restore = new ArrayDeque<>();
        private int joined;

        Session(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            server = level.getServer();
            pos = helper.absolutePos(BlockPos.ZERO).atY(150);
            float rain = level.getRainLevel(1f);
            long dayTime = level.getDayTime();
            boolean frozen = server.tickRateManager().isFrozen();
            BlockState block = level.getBlockState(pos);
            restore.push(KernCalendar.rememberDay(level));
            restore.push(() -> {
                TestClimate.fix(null);
                level.setRainLevel(rain);
                KernCalendar.setDayTime(level, dayTime);
                level.setBlock(pos, block, FLAGS);
                freeze(frozen);
            });
            override(KernCalendar.setting("calendar.seasonLengthDays"), LENGTH);
            override(KernCalendar.setting("climate.altitudeCooling"), true);
            override(WetterConfig.SNOW, true);
            level.setRainLevel(1f);
            KernCalendar.setDayTime(level, 6_000);
            freeze(true); // the calendar must not run on
        }

        private void freeze(boolean frozen) {
            server.tickRateManager().setFrozen(frozen);
            server.tickRateManager().tick(); // applies it
        }

        <T> void override(ModConfigSpec.ConfigValue<T> setting, T value) {
            T previous = setting.get();
            restore.push(() -> setting.set(previous));
            setting.set(value); // in memory only
        }

        /** By day, everywhere. */
        void setTemperature(float celsius) {
            TestClimate.fix(celsius);
        }

        void setEvent(Float celsius) {
            restore.push(() -> {
                TestClimate.startEvent(null);
                tick(1);
            });
            TestClimate.startEvent(celsius);
            tick(1);
        }

        void setDate(String season, int day) {
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "raureif season set " + season + " " + day);
            SeasonInfo date = ClimateApi.get().season(level);
            helper.assertValueEqual(
                    date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason(), season + " " + day, "date");
        }

        void setBiome(ResourceKey<Biome> biome) {
            ResourceKey<Biome> before = level.getBiome(pos).unwrapKey().orElseThrow();
            restore.push(() -> fillBiome(before));
            fillBiome(biome);
            helper.assertTrue(level.getBiome(pos).is(biome), "biome must be " + biome.location());
        }

        private void fillBiome(ResourceKey<Biome> biome) {
            FillBiomeCommand.fill(
                            level,
                            pos.offset(-8, -8, -8),
                            pos.offset(8, 8, 8),
                            level.registryAccess()
                                    .registryOrThrow(Registries.BIOME)
                                    .getHolderOrThrow(biome))
                    .orThrow();
        }

        /** Asks the game itself: what reaches the place, and what fills a cauldron there. */
        void assertFalls(Precipitation expected, String where) {
            Snowfall.INSTANCE.forget(); // everything happens within one tick here
            // The second time, the answer is known.
            for (int i = 0; i < 2; i++) {
                helper.assertValueEqual(
                        level.isRainingAt(pos.above()), expected == Precipitation.RAIN, "rain, " + where + ", " + i);
            }
            level.setBlock(pos, Blocks.CAULDRON.defaultBlockState(), FLAGS);
            for (int i = 0; i < 600 && level.getBlockState(pos).is(Blocks.CAULDRON); i++) {
                level.tickPrecipitation(pos);
            }
            Block cauldron =
                    switch (expected) {
                        case RAIN -> Blocks.WATER_CAULDRON;
                        case SNOW -> Blocks.POWDER_SNOW_CAULDRON;
                        case NONE -> Blocks.CAULDRON;
                    };
            helper.assertTrue(
                    level.getBlockState(pos).is(cauldron), where + ": cauldron is " + level.getBlockState(pos));
        }

        /**
         * Compares with the dates in the wiki, at noon and at midnight.
         *
         * @param lastByDay in the season after the coldest one, or in winter itself if it starts there
         */
        void assertDays(
                String place,
                String firstSeason,
                int firstByDay,
                int lastByDay,
                String firstAtNight,
                int nightFrom,
                String lastAtNight,
                int nightUntil) {
            String lastSeason = firstSeason.equals("winter") ? "winter" : "spring";
            assertBorder(place + " by day", 6_000, firstSeason, firstByDay, lastSeason, lastByDay);
            assertBorder(place + " at night", 18_000, firstAtNight, nightFrom, lastAtNight, nightUntil);
            KernCalendar.setDayTime(level, 6_000);
        }

        private void assertBorder(String name, int time, String from, int first, String until, int last) {
            KernCalendar.setDayTime(level, time);
            int firstDay = SEASONS.indexOf(from) * LENGTH + first;
            int lastDay = SEASONS.indexOf(until) * LENGTH + last;
            // The day before and after must have at least one moment without snow, and those in between none.
            helper.assertFalse(snowsAllDay(firstDay - 1), name + ", day before " + from + " " + first);
            helper.assertTrue(snowsAtSomeTime(firstDay), name + ", " + from + " " + first);
            helper.assertTrue(snowsAllDay(firstDay + 1), name + ", day after " + from + " " + first);
            helper.assertTrue(snowsAllDay(lastDay - 1), name + ", day before " + until + " " + last);
            helper.assertTrue(snowsAtSomeTime(lastDay), name + ", " + until + " " + last);
            helper.assertFalse(snowsAllDay(lastDay + 1), name + ", day after " + until + " " + last);
        }

        private boolean snowsAllDay(int dayOfYear) {
            return snowsAtTheStartOf(dayOfYear) && snowsAtTheStartOf(dayOfYear + 1);
        }

        private boolean snowsAtSomeTime(int dayOfYear) {
            return snowsAtTheStartOf(dayOfYear) || snowsAtTheStartOf(dayOfYear + 1);
        }

        private boolean snowsAtTheStartOf(int dayOfYear) {
            int day = (dayOfYear - 1) % (4 * LENGTH);
            setDate(SEASONS.get(day / LENGTH), day % LENGTH + 1);
            Snowfall.INSTANCE.forget(); // the game time stands still
            return !level.isRainingAt(pos.above());
        }

        /** Always the same names, because NeoForge keeps a list of all it has seen. */
        Player join(boolean withChannel) {
            String name = "snow-test-" + joined++;
            GameProfile profile =
                    new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
            restore.push(() -> remove(profile.getId()));
            Connection network = new Connection(PacketFlow.SERVERBOUND);
            EmbeddedChannel channel = new EmbeddedChannel(network);
            if (withChannel) {
                NetworkRegistry.configureMockConnection(network);
            }
            CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
            ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());
            server.getPlayerList().placeNewPlayer(network, player, cookie);
            return new Player(helper, channel, player.connection);
        }

        void tick(int count) {
            for (int i = 0; i < count; i++) {
                EventHooks.fireServerTickPost(() -> true, server);
            }
        }

        void assertReceived(Player player, String when, String... expected) {
            helper.assertValueEqual(player.receive(), List.of(expected), "messages " + when);
        }

        @Override
        public void close() {
            while (!restore.isEmpty()) {
                restore.pop().run();
            }
        }

        /** The server saves a player on removal, so the files are deleted afterwards. */
        private void remove(UUID id) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                server.getPlayerList().remove(player);
            }
            try {
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"));
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"));
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"));
                Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
