package io.github.astraljaeger.raureif.hitze.platform;

import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.github.astraljaeger.raureif.hitze.api.ExposureStage;
import io.github.astraljaeger.raureif.hitze.domain.PlayerExposure;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** When exposure rises and falls, and for whom. {@link PlayerSession} undoes everything. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class ExposureGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "exposure";
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState GLASS = Blocks.GLASS.defaultBlockState();
    private static final BlockState CAMPFIRE = Blocks.CAMPFIRE.defaultBlockState();

    private ExposureGameTests() {}

    /** The other tests rely on it: a temperature that a test sets is exact on every date. The last digit can matter. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void testsSetExactTemperatures(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            session.later(KernCalendar.rememberDay(session.level));
            session.override(KernCalendar.setting("calendar.seasonLengthDays"), 36);
            BlockPos pos = session.at(8, 0, 8);
            for (float danger : new float[] {0, -10, 12}) {
                session.setDanger(danger);
                for (String season : List.of("spring", "summer", "fall", "winter")) {
                    for (int day = 1; day <= 36; day++) {
                        session.run(null, "raureif season set " + season + " " + day);
                        for (float celsius : new float[] {-60, -12, 0, 5, 15, 28, 32, 35}) {
                            TestClimate.fix(celsius);
                            helper.assertValueEqual(
                                    ClimateApi.get().temperature(session.level, pos),
                                    celsius,
                                    "temperature on day " + day + " of " + season + " with " + danger);
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    /** Once per second, at the speed of the spec, and TMP-1. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyAnEventGoesBeyond75(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            for (int sign : new int[] {-1, 1}) {
                session.expose(player, 0);
                TestClimate.fix(sign < 0 ? -10f : 42f);
                session.ticks(player, 19);
                float early = ExposureApi.get().exposure(player);
                session.ticks(player, 1);
                session.assertExposure(player, sign * 0.5f, "after a second");
                helper.assertTrue(early == 0 || early == sign * 0.5f, "only one step per second: " + early);
                session.seconds(player, 49);
                session.assertExposure(player, sign * 25, "after 50 seconds");
                session.seconds(player, 1_000);
                session.assertExposure(player, sign * 75, "without an event");
                session.setDanger(-sign * 5f);
                session.seconds(player, 100);
                session.assertExposure(player, sign * 75, "with an event in the other direction");
                session.setDanger(sign * 5f);
                session.seconds(player, 10);
                session.assertExposure(player, sign * 80, "10 seconds into an event");
                session.setDanger(0);
                session.seconds(player, 1);
                session.assertExposure(player, sign * 78, "a second after the event");
                session.seconds(player, 100);
                session.assertExposure(player, sign * 75, "long after the event");
                TestClimate.fix(15f);
                session.seconds(player, 10);
                session.assertExposure(player, sign * 55, "10 seconds in comfort");
                session.seconds(player, 100);
                session.assertExposure(player, 0, "at last");
            }
            session.override(HitzeConfig.RATE, 4.0);
            TestClimate.fix(-10f);
            session.seconds(player, 1);
            session.assertExposure(player, -2, "with a higher rate");
        }
        helper.succeed();
    }

    /** TMP-3: the same roofs as for Kern, and one climate underground. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void roofsAndCaves(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            BlockPos above = session.at(8, 20, 8);
            // Place, temperature outside, degrees of discomfort under the open sky and below a roof
            float[][] cases = {{-8, -8, 0}, {-15, -15, 0}, {-20, -20, -2.5f}, {48, 16, 0}, {60, 28, 5.5f}, {15, 0, 0}};
            for (float[] each : cases) {
                TestClimate.fix(each[0]);
                session.set(above, AIR);
                assertClose(helper, surroundings.discomfort(player), each[1], "open sky at " + each[0]);
                for (Block roof : List.of(Blocks.GLASS, Blocks.OAK_LEAVES, Blocks.STONE_SLAB, Blocks.STONE)) {
                    session.set(above, roof.defaultBlockState());
                    assertClose(helper, surroundings.discomfort(player), each[2], roof + " at " + each[0]);
                }
            }
            // Below y = 40, but above the ground of this flat world.
            BlockPos deep = new BlockPos(player.getBlockX(), 39, player.getBlockZ());
            TestClimate.fix(-40f);
            session.set(above, GLASS);
            player.moveTo(deep.getX() + 0.5, 39, deep.getZ() + 0.5);
            assertClose(helper, surroundings.discomfort(player), 0, "underground");
            assertClose(helper, Surroundings.felt(surroundings.at(session.level, deep), -40), 12, "underground");
            assertClose(helper, Surroundings.felt(surroundings.at(session.level, deep.above()), -40), -12.5f, "at y = 40");
            session.set(above, AIR);
            assertClose(helper, surroundings.discomfort(player), -40, "in an open pit");
        }
        helper.succeed();
    }

    private static void assertClose(GameTestHelper helper, float actual, float expected, String name) {
        helper.assertTrue(Math.abs(actual - expected) < 0.001, name + ": " + actual + ", not " + expected);
    }

    /** TMP-4: 8 blocks, without a roof, and walls do not matter. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void heatSourcesStopTheCold(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            TestClimate.fix(-30f);
            // Fire needs something below it.
            session.set(session.at(0, -1, 8), Blocks.STONE.defaultBlockState());
            session.set(session.at(8, 8, 8), GLASS);
            for (BlockState source : List.of(
                    CAMPFIRE,
                    Blocks.LAVA.defaultBlockState(),
                    Blocks.MAGMA_BLOCK.defaultBlockState(),
                    Blocks.FIRE.defaultBlockState())) {
                session.set(session.at(0, 0, 8), source);
                assertClose(helper, surroundings.discomfort(player), 0, "8 blocks from " + source);
                session.set(session.at(0, 0, 8), AIR);
                session.set(session.at(8, 9, 8), source);
                helper.assertValueEqual(session.level.getBlockState(session.at(8, 9, 8)), source, "placed block");
                assertClose(helper, surroundings.discomfort(player), -7.5f, "below glass, 9 blocks from " + source);
                session.set(session.at(8, 9, 8), AIR);
            }
            session.set(session.at(8, 8, 8), AIR);
            session.set(session.at(5, 0, 8), Blocks.STONE.defaultBlockState());
            session.set(session.at(4, 0, 8), CAMPFIRE);
            assertClose(helper, surroundings.discomfort(player), 0, "behind a wall");
            session.set(session.at(4, 0, 8), CAMPFIRE.setValue(CampfireBlock.LIT, false));
            assertClose(helper, surroundings.discomfort(player), -30, "a campfire that is not lit");
            session.set(session.at(4, 0, 8), AIR);
            for (var item : List.of(Items.TORCH, Items.LAVA_BUCKET)) {
                player.getInventory().setItem(player.getInventory().selected, new ItemStack(item));
                assertClose(helper, surroundings.discomfort(player), -30, "with " + item + " in the hand");
            }
            player.setRemainingFireTicks(100);
            assertClose(helper, surroundings.discomfort(player), 0, "while burning");
            TestClimate.fix(40f);
            assertClose(helper, surroundings.discomfort(player), 8, "burning in the heat");
            player.setRemainingFireTicks(0);
            session.set(session.at(4, 0, 8), CAMPFIRE);
            assertClose(helper, surroundings.discomfort(player), 8, "a campfire in the heat");
        }
        helper.succeed();
    }

    /** By far the slowest part must not run without need. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void heatIsOnlySearchedInTheCold(GameTestHelper helper) {
        int[] searches = {0};
        ClimateApi counting = (ClimateApi) Proxy.newProxyInstance(
                ClimateApi.class.getClassLoader(), new Class<?>[] {ClimateApi.class}, (proxy, method, arguments) -> {
                    searches[0] += method.getName().equals("hasHeatSourceNearby") ? 1 : 0;
                    return method.invoke(ClimateApi.get(), arguments);
                });
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Surroundings surroundings = new Surroundings(counting);
            for (float temperature : new float[] {0, 15, 32, 50}) {
                TestClimate.fix(temperature);
                surroundings.discomfort(player);
            }
            session.set(session.at(8, 20, 8), GLASS);
            TestClimate.fix(-10f);
            surroundings.discomfort(player);
            helper.assertValueEqual(searches[0], 0, "searches where it is comfortable or hot");
            TestClimate.fix(-20f);
            surroundings.discomfort(player);
            helper.assertValueEqual(searches[0], 1, "searches in the cold");
        }
        helper.succeed();
    }

    /** TMP-5, and Fire Resistance from TMP-6. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void waterAndFireResistanceStopTheHeat(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            BlockPos feet = session.at(8, 0, 8);
            session.set(feet.below(), Blocks.STONE.defaultBlockState());
            TestClimate.fix(50f);
            player.baseTick();
            assertClose(helper, surroundings.discomfort(player), 18, "dry");
            session.set(feet, Blocks.WATER.defaultBlockState());
            player.baseTick();
            helper.assertTrue(player.isInWater(), "the test needs a wet player");
            assertClose(helper, surroundings.discomfort(player), 0, "in water");
            TestClimate.fix(-10f);
            assertClose(helper, surroundings.discomfort(player), -10, "in cold water, which is no warmer or colder");
            session.set(feet, AIR);
            player.baseTick();
            TestClimate.fix(50f);
            player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_000));
            assertClose(helper, surroundings.discomfort(player), 0, "with Fire Resistance");
            session.expose(player, 60);
            session.seconds(player, 5);
            session.assertExposure(player, 50, "with Fire Resistance");
            TestClimate.fix(-10f);
            assertClose(helper, surroundings.discomfort(player), -10, "Fire Resistance in the cold");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void waterBottleTakesAway25(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
            session.expose(player, 60);
            session.seconds(player, 1);
            session.expose(player, 60);
            drink(player, water);
            session.assertExposure(player, 35, "after a water bottle");
            session.assertStage(player, ExposureStage.NOTICEABLE, "after a water bottle");
            drink(player, water);
            drink(player, water);
            session.assertExposure(player, 0, "after three of them");
            session.expose(player, -60);
            drink(player, water);
            session.assertExposure(player, -60, "against the cold");
            session.expose(player, 60);
            for (ItemStack other : List.of(
                    PotionContents.createItemStack(Items.POTION, Potions.HEALING),
                    PotionContents.createItemStack(Items.POTION, Potions.AWKWARD),
                    new ItemStack(Items.HONEY_BOTTLE),
                    new ItemStack(Items.MILK_BUCKET),
                    new ItemStack(Items.APPLE))) {
                drink(player, other);
                session.assertExposure(player, 60, "after " + other);
            }
            helper.assertTrue(water.has(DataComponents.POTION_CONTENTS), "the test needs a water bottle");
        }
        helper.succeed();
    }

    /** What the game does when a player has finished. */
    private static void drink(ServerPlayer player, ItemStack stack) {
        ItemStack before = stack.copy();
        EventHooks.onItemUseFinish(player, before, 0, stack.copy().finishUsingItem(player.level(), player));
    }

    /** It is hot below the roof of the Nether, where everything counts as sheltered, and mild in the End. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void otherDimensions(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Surroundings surroundings = Exposures.INSTANCE.surroundings();
            session.expose(player, 30);
            ServerLevel nether = session.server.getLevel(Level.NETHER);
            nether.getChunk(0, 0);
            for (int y : new int[] {100, 20}) {
                player = travel(player, nether, y);
                BlockPos pos = player.blockPosition();
                helper.assertTrue(ClimateApi.get().isSheltered(nether, pos), "sheltered at y = " + y);
                float expected = ClimateApi.get().temperature(nether, pos) - 32;
                helper.assertTrue(expected > 0, "the test needs a hot place");
                assertClose(helper, surroundings.discomfort(player), expected, "Nether at y = " + y);
            }
            session.assertExposure(player, 30, "is kept when travelling");
            session.seconds(player, 10_000);
            session.assertExposure(player, 75, "in the Nether");
            player = travel(player, session.server.getLevel(Level.END), 100);
            assertClose(helper, surroundings.discomfort(player), 0, "End");
            session.seconds(player, 5);
            session.assertExposure(player, 65, "in the End");
            travel(player, session.level, 150);
        }
        helper.succeed();
    }

    private static ServerPlayer travel(ServerPlayer player, ServerLevel level, int y) {
        return (ServerPlayer) player.changeDimension(new DimensionTransition(
                level, new Vec3(0.5, y, 0.5), Vec3.ZERO, 0f, 0f, DimensionTransition.DO_NOTHING));
    }

    /** TMP-7: after the first join and after a respawn, but not after each login. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void fiveMinutesWithoutExposure(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            TestClimate.fix(-20f);
            session.setDanger(-20f);
            ServerPlayer player = session.joinForTheFirstTime(true);
            session.seconds(player, 200);
            // Leaves and comes back.
            CompoundTag saved = player.saveWithoutId(new CompoundTag());
            player.setData(ExposureData.TYPE, new PlayerExposure(-50, 7));
            player.load(saved);
            helper.assertValueEqual(player.getData(ExposureData.TYPE).protectedTicks(), 100 * 20, "ticks left");
            session.prepare(player);
            session.seconds(player, 100);
            session.assertExposure(player, 0, "in the first 5 minutes");
            session.seconds(player, 10);
            session.assertExposure(player, -10, "after them");

            player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            session.assertExposure(player, 0, "when dead");
            player = session.respawn(player, false);
            session.seconds(player, 300);
            session.assertExposure(player, 0, "in the first 5 minutes after a respawn");
            session.seconds(player, 10);
            session.assertExposure(player, -10, "after those");

            // Coming back from the End is no new life. The first time, there are credits.
            player.showEndCredits();
            helper.assertTrue(player.isRemoved(), "the test needs a player in the credits");
            session.ticks(player, 100);
            player = session.respawn(player, true);
            session.assertExposure(player, -10, "after the End");
            session.seconds(player, 1);
            session.assertExposure(player, -11, "a second later");

            // Neither for the stage, which ends 5 points below its start.
            session.expose(player, -75);
            TestClimate.fix(15f);
            session.setDanger(0);
            session.seconds(player, 2);
            session.assertStage(player, ExposureStage.SEVERE, "at 71, before the End");
            player = session.respawn(player, true);
            session.assertStage(player, ExposureStage.SEVERE, "at 71, after the End");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void savedDataIsSafe(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            player.setData(ExposureData.TYPE, new PlayerExposure(-62.5f, 1_234));
            CompoundTag saved = player.saveWithoutId(new CompoundTag());
            CompoundTag own = saved.getCompound("neoforge:attachments").getCompound("raureif_hitze:exposure");
            helper.assertValueEqual(own.getAllKeys().size(), 3, "saved values in " + own);
            helper.assertValueEqual(own.getInt("version"), 1, "version");
            player.setData(ExposureData.TYPE, new PlayerExposure(1, 1));
            player.load(saved);
            PlayerExposure loaded = player.getData(ExposureData.TYPE);
            helper.assertValueEqual(loaded.value(), -62.5f, "loaded value");
            helper.assertValueEqual(loaded.protectedTicks(), 1_234, "loaded ticks");
            helper.assertValueEqual(loaded.stage().name(), "STRONG", "loaded stage");

            own.putFloat("value", Float.NaN);
            own.putString("protectedTicks", "damaged");
            player.load(saved);
            helper.assertValueEqual(player.getData(ExposureData.TYPE).value(), 0f, "damaged value");
            own.putInt("version", 2);
            own.putFloat("value", 50);
            player.load(saved);
            loaded = player.getData(ExposureData.TYPE);
            helper.assertValueEqual(loaded.value(), 0f, "from a later version");
            helper.assertValueEqual(loaded.protectedTicks(), PlayerExposure.PROTECTED_TICKS, "from a later version");
        }
        helper.succeed();
    }

    /** TMP-6, and nobody else than players. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void onlyRealPlayersInSurvivalFeelIt(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            TestClimate.fix(-20f);
            for (GameType mode : GameType.values()) {
                ServerPlayer player = session.join();
                player.setGameMode(mode);
                session.seconds(player, 10);
                boolean feels = mode == GameType.SURVIVAL || mode == GameType.ADVENTURE;
                session.assertExposure(player, feels ? -10 : 0, "in " + mode);
            }
            ServerPlayer fake = FakePlayerFactory.getMinecraft(session.level);
            BlockPos pos = session.at(8, 0, 8);
            fake.moveTo(pos.getX(), pos.getY(), pos.getZ());
            for (int tick = 0; tick < 100; tick++) {
                fake.tickCount++;
                EventHooks.firePlayerTickPost(fake);
            }
            helper.assertFalse(fake.hasData(ExposureData.TYPE), "data of a fake player");
            session.assertExposure(fake, 0, "of a fake player");

            Villager villager = EntityType.VILLAGER.create(session.level);
            villager.moveTo(pos.getX(), pos.getY(), pos.getZ());
            for (int tick = 0; tick < 100; tick++) {
                villager.baseTick();
            }
            helper.assertFalse(villager.hasData(ExposureData.TYPE), "data of a villager");
            helper.assertValueEqual(villager.getHealth(), villager.getMaxHealth(), "health of a villager");
            LivingEntity any = villager;
            helper.assertTrue(
                    any.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().isEmpty(), "slower villager");

            // A player of another mod, whose client does not know Hitze.
            ServerPlayer other = session.joinForTheFirstTime(false);
            session.expose(other, -60);
            session.seconds(other, 10);
            session.assertExposure(other, -70, "of a player without the client");
            helper.assertValueEqual(session.sent(other), List.of(), "sent to a client that would not understand it");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void frozenGameDoesNotCount(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            TestClimate.fix(-20f);
            var rate = session.server.tickRateManager();
            session.later(() -> {
                rate.setFrozen(false);
                rate.tick();
            });
            rate.setFrozen(true);
            rate.tick();
            session.seconds(player, 10);
            session.assertExposure(player, 0, "while frozen");
            rate.setFrozen(false);
            rate.tick();
            session.seconds(player, 10);
            session.assertExposure(player, -10, "afterwards");
        }
        helper.succeed();
    }

    /** With what is left from before in the saved data, which must stay as it is. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void nothingHappensWhileRaureifIsOff(GameTestHelper helper) {
        for (float value : new float[] {-80, 80}) {
            try (PlayerSession session = new PlayerSession(helper)) {
                TestClimate.fix(value < 0 ? -20f : 50f);
                ServerPlayer player = session.join();
                session.expose(player, value);
                session.switchRaureifOff();
                session.seconds(player, 10);
                helper.assertValueEqual(player.getData(ExposureData.TYPE).value(), value, "saved value");
                session.assertExposure(player, 0, "while off");
                session.assertStage(player, ExposureStage.COMFORTABLE, "while off");
                helper.assertValueEqual(session.sent(player), List.of(), "sent while off");
                for (var attribute : List.of(Attributes.MOVEMENT_SPEED, Attributes.BLOCK_BREAK_SPEED)) {
                    helper.assertTrue(player.getAttribute(attribute).getModifiers().isEmpty(), "effects while off");
                }
                player.getFoodData().setExhaustion(0);
                player.causeFoodExhaustion(1);
                helper.assertValueEqual(player.getFoodData().getExhaustionLevel(), 1f, "hunger while off");
                drink(player, PotionContents.createItemStack(Items.POTION, Potions.WATER));
                player.setGameMode(GameType.CREATIVE);
                player.setGameMode(GameType.SURVIVAL);
                player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
                helper.assertValueEqual(player.getData(ExposureData.TYPE).value(), value, "saved value at the end");
                session.removeItems();
            }
        }
        helper.succeed();
    }

    /** API-5 and API-9: the numbers that others see. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void apiShowsTheState(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            helper.assertValueEqual(
                    ExposureApi.get().comfortRange(player), new ComfortRange(0, 32), "comfort range");
            Map<Float, ExposureStage> stages = Map.of(
                    -10f, ExposureStage.COMFORTABLE,
                    30f, ExposureStage.NOTICEABLE,
                    -50f, ExposureStage.STRONG,
                    75f, ExposureStage.SEVERE,
                    -100f, ExposureStage.HARMFUL);
            stages.forEach((value, stage) -> {
                session.expose(player, value);
                session.assertStage(player, stage, "at " + value);
            });
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            session.assertExposure(player, 0, "at once when switched off");
            session.assertStage(player, ExposureStage.COMFORTABLE, "at once when switched off");
        }
        helper.succeed();
    }
}
