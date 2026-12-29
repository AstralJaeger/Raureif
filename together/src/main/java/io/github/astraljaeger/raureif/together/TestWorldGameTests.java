package io.github.astraljaeger.raureif.together;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.scores.ScoreboardSaveData;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Whether {@link TestWorld} really finds what a test leaves behind, and puts it back. */
@GameTestHolder(TogetherMod.ID)
@PrefixGameTestTemplate(false)
public final class TestWorldGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "test_world";

    private TestWorldGameTests() {}

    /** So that a new mod cannot be forgotten. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eachModDescribesItsState(GameTestHelper helper) {
        helper.assertValueEqual(
                TestWorld.states().stream().map(ModState::mod).toList(),
                List.of(System.getProperty("raureif.mods").split(",")).stream().sorted().toList(),
                "mods with a ModState beside their tests");
        helper.succeed();
    }

    /** Each mod changes everything that it describes. All of that must be found, and a reset must bring all of it back. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void leftoversOfModsAreFound(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LevelChunk chunk = level.getChunkAt(helper.absolutePos(BlockPos.ZERO));
        WorldSnapshot world = new WorldSnapshot(level.getServer());
        for (ModState state : TestWorld.states()) {
            TestWorld.reset(level.getServer());
            Map<String, Object> before = describe(state, level.getServer());
            helper.assertFalse(before.isEmpty(), state.mod() + " describes nothing");
            TestWorld.Look look = new TestWorld.Look(level.getServer());
            state.disturb(level, chunk);
            Map<String, Object> disturbed = describe(state, level.getServer());
            List<WorldSnapshot.Leftover> found = look.leftovers(Set.of(state.mod()));
            before.forEach((name, value) -> {
                helper.assertFalse(value.equals(disturbed.get(name)), state.mod() + " does not disturb: " + name);
                helper.assertTrue(
                        found.stream().anyMatch(leftover -> leftover.text().startsWith(state.mod() + " " + name + ": ")),
                        "not found: " + name + " of " + state.mod());
            });
            TestWorld.reset(level.getServer());
            helper.assertValueEqual(describe(state, level.getServer()), before, state.mod() + " after a reset");
        }
        // A reset puts new objects into the storage. The rest of this test world knows the old ones.
        world.leftovers().forEach(leftover -> leftover.undo().run());
        helper.succeed();
    }

    private static Map<String, Object> describe(ModState state, MinecraftServer server) {
        Map<String, Object> all = new HashMap<>();
        state.describe(server, new ModState.Report() {
            @Override
            public void add(String name, Object value) {
                all.put(name, value);
            }

            @Override
            public void addForOwnTests(String name, Object value) {
                all.put(name, value);
            }
        });
        return all;
    }

    /** What belongs to the game, one after the other. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void leftoversInTheGameAreFound(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos pos = helper.absolutePos(BlockPos.ZERO).atY(150);
        ServerLevelData data = (ServerLevelData) level.getLevelData();
        String chunk = "in the chunk " + level.getChunkAt(pos).getPos();

        assertFound(helper, "game rule doMobLoot", () -> level.getGameRules()
                .getRule(GameRules.RULE_DOMOBLOOT)
                .set(false, server));
        assertFound(helper, "difficulty", () -> server.setDifficulty(Difficulty.HARD, true));
        assertFound(helper, "freeze of the game", () -> {
            server.tickRateManager().setFrozen(true);
            server.tickRateManager().tick();
        });
        assertFound(helper, "game time", () -> data.setGameTime(level.getGameTime() + 5));
        assertFound(helper, "time of day", () -> level.setDayTime(level.getDayTime() + 5));
        assertFound(helper, "weather", () -> level.setRainLevel(0.5f));
        ModConfig config = ModConfigs.getConfigSet(ModConfig.Type.SERVER).stream()
                .filter(each -> each.getModId().equals("raureif_kern"))
                .findFirst()
                .orElseThrow();
        ModConfigSpec.ConfigValue<Integer> length =
                ((ModConfigSpec) config.getSpec()).getValues().get("calendar.seasonLengthDays");
        assertFound(helper, "setting raureif_kern calendar seasonLengthDays", () -> length.set(length.get() + 1));
        assertFound(helper, "another object for the saved data raureif_kern_calendar", () -> level.getDataStorage()
                .set("raureif_kern_calendar", new ScoreboardSaveData(level.getScoreboard())));
        assertFound(helper, "Block{minecraft:stone} at", () -> helper.getLevel()
                .setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()));
        assertFound(helper, "biome minecraft:desert " + chunk, () -> FillBiomeCommand.fill(
                level,
                pos,
                pos.above(),
                level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.DESERT)));
        // Water that the test has built itself, but not that it flows on
        BlockState before = level.getBlockState(pos);
        level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.getFluidTicks().clearArea(new BoundingBox(pos));
        assertFound(helper, "planned updates of [minecraft:water at", () -> level.scheduleTick(pos, Fluids.WATER, 100));
        level.setBlock(pos, before, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        assertFound(helper, "pig at", () -> EntityType.PIG.spawn(level, pos, MobSpawnType.COMMAND));
        assertFound(helper, "file raureif_gametest in the world", () -> server.getWorldPath(LevelResource.ROOT)
                .resolve("raureif_gametest")
                .toFile()
                .mkdir());
        assertPlayerIsForgotten(helper, pos);
        Consumer<ServerTickEvent.Post> listener = event -> {};
        assertFound(
                helper,
                "event listener of " + TestWorldGameTests.class.getName(),
                () -> NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, listener));
        helper.succeed();
    }

    /** The game saves players who leave, and gives that to the next one with the same name. */
    private static void assertPlayerIsForgotten(GameTestHelper helper, BlockPos pos) {
        assertFound(helper, "player left-behind", () -> join(helper).moveTo(pos, 0f, 0f));
        WorldSnapshot world = new WorldSnapshot(helper.getLevel().getServer());
        ServerPlayer next = join(helper);
        boolean remembers = next.blockPosition().equals(pos);
        world.leftovers().forEach(leftover -> leftover.undo().run());
        helper.assertFalse(remembers, "the next player must not begin where the last one was");
    }

    private static ServerPlayer join(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        String name = "left-behind";
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(network);
        NetworkRegistry.configureMockConnection(network);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        return player;
    }

    /** Exactly this is found, and nothing any more after it was put back. */
    private static void assertFound(GameTestHelper helper, String what, Runnable leaveBehind) {
        WorldSnapshot world = new WorldSnapshot(helper.getLevel().getServer());
        leaveBehind.run();
        List<WorldSnapshot.Leftover> found = new ArrayList<>(world.leftovers());
        found.forEach(leftover -> leftover.undo().run());
        helper.assertTrue(
                found.size() == 1 && found.get(0).text().startsWith(what),
                what + " must be found: " + TestWorld.describe(found));
        List<WorldSnapshot.Leftover> later = world.leftovers();
        helper.assertTrue(later.isEmpty(), what + " must be put back, but " + TestWorld.describe(later));
    }
}
