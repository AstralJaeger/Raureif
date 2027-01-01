package io.github.astraljaeger.raureif.dunst.platform;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.SeasonInfo;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The entries for machines, next to the real mods. Each machine is fed as a player would do it, and then runs by itself. */
@GameTestHolder("raureif_packtest_machines")
@PrefixGameTestTemplate(false)
public final class PackGameTests {
    private static final String TEMPLATE = "empty";

    private PackGameTests() {}

    /** Each entry has a block, and all of its states exist. A new version of a mod can change that. */
    @GameTest(template = TEMPLATE)
    public static void allEntriesFit(GameTestHelper helper) throws IOException {
        JsonObject values;
        try (InputStreamReader file = new InputStreamReader(
                DunstMod.class.getResourceAsStream("/data/raureif_dunst/data_maps/block/emissions.json"), StandardCharsets.UTF_8)) {
            values = JsonParser.parseReader(file).getAsJsonObject().getAsJsonObject("values");
        }
        Set<String> loaded = new TreeSet<>();
        try (SmokeGameTests.Log log = new SmokeGameTests.Log(Burning.class)) {
            BuiltInRegistries.BLOCK.getDataMap(Emission.DATA_MAP).forEach((block, emission) -> {
                loaded.add(block.location().toString());
                Burning.Rule rule = Burning.compile(BuiltInRegistries.BLOCK.getOrThrow(block), emission);
                helper.assertFalse(rule.cases().isEmpty(), block.location() + " has a wrong state");
            });
            helper.assertValueEqual(log.lines, List.of(), "messages");
        }
        helper.assertValueEqual(loaded, new TreeSet<>(values.keySet()), "entries");
        helper.assertTrue(RealMachine.state("immersiveengineering:furnace_heater").is(Burning.ELECTRIC_HEATERS), "the heater");
        helper.succeed();
    }

    /** A structure of Immersive Engineering, which the mod itself builds and forms. Its classes are only found by name. */
    private record Multiblock(GameTestHelper helper, List<BlockPos> parts, RealMachine master) {
        static Multiblock build(GameTestHelper helper, String name) {
            RealMachine.waitUntilMachinesTick(helper);
            ServerLevel level = helper.getLevel();
            BlockPos origin = helper.absolutePos(BlockPos.ZERO).above(20);
            try {
                Class<?> type = Class.forName("blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler$IMultiblock");
                Object multiblock = Class.forName("blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler")
                        .getMethod("getByUniqueName", ResourceLocation.class)
                        .invoke(null, ResourceLocation.fromNamespaceAndPath("immersiveengineering", name));
                List<BlockPos> parts = new ArrayList<>();
                for (Object each : (List<?>) type.getMethod("getStructure", Level.class).invoke(multiblock, level)) {
                    StructureTemplate.StructureBlockInfo block = (StructureTemplate.StructureBlockInfo) each;
                    if (!block.state().isAir()) {
                        BlockPos pos = origin.offset(block.pos());
                        level.setBlock(pos, block.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        parts.add(pos);
                    }
                }
                BlockPos trigger = origin.offset((BlockPos) type.getMethod("getTriggerOffset").invoke(multiblock));
                Object isFormed = type.getMethod("createStructure", Level.class, BlockPos.class, Direction.class, Player.class)
                        .invoke(multiblock, level, trigger, Direction.SOUTH, FakePlayerFactory.getMinecraft(level));
                helper.assertValueEqual(isFormed, true, name + " is formed");
                List<BlockPos> masters = parts.stream()
                        .filter(pos -> new RealMachine(helper, pos).shown("multiblockslave").equals("false"))
                        .toList();
                helper.assertValueEqual(masters.size(), 1, "main blocks of " + name);
                return new Multiblock(helper, parts, new RealMachine(helper, masters.get(0)));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        void insertAnywhere(String item, int count) {
            for (BlockPos part : parts) {
                try {
                    new RealMachine(helper, part).insert(item, count);
                    return;
                } catch (GameTestAssertException e) {
                    // Not through this block.
                }
            }
            helper.fail("no part takes " + item);
        }

        void assertSmoke(double expected, boolean hot, String when) {
            Burning.forgetFailures();
            double smoke = parts.stream()
                    .map(pos -> helper.getLevel().getChunkAt(pos))
                    .distinct()
                    .flatMap(chunk -> Burning.sources(chunk).stream())
                    .filter(source -> parts.contains(source.pos()))
                    .mapToDouble(Burning.Source::smoke)
                    .sum();
            String what = master.state() + " " + when + ", " + master.saved();
            helper.assertValueEqual(smoke, expected, "smoke of all parts of " + what);
            helper.assertValueEqual(master.isHot(), hot, "heat of " + what);
        }
    }

    /** A cloche grows plants by itself. So it takes as long in a blizzard in the middle of winter as in summer. */
    @GameTest(template = TEMPLATE, batch = "real_gardenCloche", timeoutTicks = 400, skyAccess = true)
    public static void gardenCloche(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SeasonInfo date = ClimateApi.get().season(level);
        run(level, "raureif season set summer 18");
        int inSummer = ticksOfCloche(helper, 0);
        helper.assertTrue(inSummer > 20, "ticks in summer: " + inSummer);
        run(level, "raureif season set winter 18");
        boolean cycle = level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        // Servers for tests hold the sky clear in two ways, and then there would be no blizzard.
        run(level, "gamerule doWeatherCycle true");
        level.setWeatherParameters(0, 0, false, false);
        helper.runAfterDelay(2, () -> run(level, "raureif event start blizzard"));
        helper.runAfterDelay(20, () -> {
            try {
                helper.assertTrue(
                        ClimateApi.get().conditions(level).contains(ResourceLocation.parse("raureif_wetter:blizzard")), "a blizzard");
                BlockPos outside = helper.absolutePos(BlockPos.ZERO).above(35);
                helper.assertFalse(
                        CommonHooks.canCropGrow(level, outside, Blocks.WHEAT.defaultBlockState(), true), "wheat beside the cloche");
                helper.assertValueEqual(ticksOfCloche(helper, 10), inSummer, "ticks in the blizzard");
            } finally {
                run(level, "raureif event stop");
                run(level, "gamerule doWeatherCycle " + cycle);
                level.setWeatherParameters(20_000_000, 20_000_000, false, false);
                run(level, "raureif season set " + date.season().name().toLowerCase(Locale.ROOT) + " " + date.dayOfSeason());
            }
            helper.succeed();
        });
    }

    private static void run(ServerLevel level, String command) {
        level.getServer()
                .getCommands()
                .performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** @return ticks until the first wheat of a new cloche */
    private static int ticksOfCloche(GameTestHelper helper, int up) {
        RealMachine ground = RealMachine.place(helper, up, "minecraft:stone");
        ground.use("immersiveengineering:cloche");
        RealMachine cloche = new RealMachine(helper, ground.pos.north()); // the side that is clicked
        helper.assertTrue(cloche.state().is(RealMachine.state("immersiveengineering:cloche").getBlock()), "a cloche, not " + cloche.state());
        cloche.load("{Items:[{Slot:0b,id:\"minecraft:dirt\",count:1},{Slot:1b,id:\"minecraft:wheat_seeds\",count:1}]}");
        helper.assertTrue(cloche.fill(cloche.pos, "minecraft:water", 4_000), "it takes water");
        int ticks = 0;
        while (!cloche.saved().toString().contains("\"minecraft:wheat\"") && ticks < 5_000) {
            cloche.charge(1_000);
            tick(helper.getLevel(), cloche.level.getBlockEntity(cloche.pos));
            ticks++;
        }
        helper.assertTrue(ticks < 5_000, "no wheat: " + cloche.saved());
        for (int y = 2; y >= 0; y--) {
            helper.getLevel().removeBlock(cloche.pos.above(y), false);
        }
        helper.getLevel().removeBlock(ground.pos, false);
        return ticks;
    }

    private static <T extends BlockEntity> void tick(ServerLevel level, T entity) {
        @SuppressWarnings("unchecked")
        BlockEntityTicker<T> ticker =
                (BlockEntityTicker<T>) entity.getBlockState().getTicker(level, entity.getType());
        ticker.tick(level, entity.getBlockPos(), entity.getBlockState(), entity);
    }

    /** All stages of the burner of Create. */
    @GameTest(template = TEMPLATE, batch = "real_blazeBurner", timeoutTicks = 400)
    public static void blazeBurner(GameTestHelper helper) {
        RealMachine burner = RealMachine.place(helper, "create:blaze_burner");
        burner.check(0, false, "without a blaze");
        burner.level.setBlockAndUpdate(burner.pos, RealMachine.state("create:lit_blaze_burner"));
        burner.check(0, true, "with a flame");
        burner.level.setBlockAndUpdate(burner.pos, RealMachine.state("create:blaze_burner", "blaze=smouldering"));
        burner.check(0, true, "with a blaze, but without fuel");
        burner.use("minecraft:stick");
        helper.assertValueEqual(burner.shown("blaze"), "fading", "with a stick");
        burner.check(1, true, "with a stick");
        burner.use("minecraft:coal");
        helper.assertValueEqual(burner.shown("blaze"), "kindled", "with coal");
        burner.check(1, true, "with coal");
        burner.use("create:blaze_cake");
        helper.assertValueEqual(burner.shown("blaze"), "seething", "with a blaze cake");
        burner.check(2, true, "with a blaze cake");
        helper.succeed();
    }

    /** Burns anything that a furnace does. */
    @GameTest(template = TEMPLATE, batch = "real_fuelwoodHeater", timeoutTicks = 400)
    public static void fuelwoodHeater(GameTestHelper helper) {
        RealMachine machine = RealMachine.place(helper, "mekanism:fuelwood_heater");
        machine.check(0, false, "without fuel");
        machine.insert("minecraft:coal", 1);
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(machine.shown("active"), "true", "active");
            machine.check(1, true, "running");
            helper.succeed();
        });
    }

    /** Electric, so it warms without smoke. */
    @GameTest(template = TEMPLATE, batch = "real_resistiveHeater", timeoutTicks = 400)
    public static void resistiveHeater(GameTestHelper helper) {
        RealMachine machine = RealMachine.place(helper, "mekanism:resistive_heater");
        machine.check(0, false, "without fuel");
        machine.charge(100_000);
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(machine.shown("active"), "true", "active");
            machine.check(0, true, "running");
            helper.succeed();
        });
    }

    /** Turns coal into lava. */
    @GameTest(template = TEMPLATE, batch = "real_heatGenerator", timeoutTicks = 400)
    public static void heatGenerator(GameTestHelper helper) {
        RealMachine machine = RealMachine.place(helper, "mekanismgenerators:heat_generator");
        machine.check(0, false, "without fuel");
        machine.insert("minecraft:coal", 32);
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(machine.shown("active"), "true", "active");
            machine.check(2, true, "running");
            helper.succeed();
        });
    }

    /** Burns bio fuel. */
    @GameTest(template = TEMPLATE, batch = "real_bioGenerator", timeoutTicks = 400)
    public static void bioGenerator(GameTestHelper helper) {
        RealMachine machine = RealMachine.place(helper, "mekanismgenerators:bio_generator");
        machine.check(0, false, "without fuel");
        machine.insert("mekanism:bio_fuel", 8);
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(machine.shown("active"), "true", "active");
            machine.check(1, true, "running");
            helper.succeed();
        });
    }

    /** Hydrogen leaves nothing but water behind, ethene does. */
    @GameTest(template = TEMPLATE, batch = "real_gasBurningGenerator", timeoutTicks = 400)
    public static void gasBurningGenerator(GameTestHelper helper) {
        RealMachine clean = RealMachine.place(helper, "mekanismgenerators:gas_burning_generator");
        RealMachine dirty = RealMachine.place(helper, 4, "mekanismgenerators:gas_burning_generator");
        clean.check(0, false, "without gas");
        clean.load("{chemical_tanks: [{tank: 0b, stored: {id: \"mekanism:hydrogen\", amount: 10000L}}]}");
        dirty.load("{chemical_tanks: [{tank: 0b, stored: {id: \"mekanism:ethene\", amount: 10000L}}]}");
        // They stop when they are full, so somebody has to take the energy.
        for (RealMachine machine : List.of(clean, dirty)) {
            for (Direction side : Direction.values()) {
                machine.level.setBlockAndUpdate(machine.pos.relative(side), RealMachine.state("powah:energy_cell_nitro"));
            }
        }
        helper.runAfterDelay(20, () -> {
            for (RealMachine machine : List.of(clean, dirty)) {
                helper.assertValueEqual(machine.shown("active"), "true", "active, " + machine.saved());
            }
            clean.check(0, false, "with hydrogen");
            dirty.check(2, false, "with ethene, " + dirty.saved());
            helper.succeed();
        });
    }

    /** Nothing burns in them. */
    @GameTest(template = TEMPLATE, batch = "real_otherGenerators", timeoutTicks = 400)
    public static void otherGenerators(GameTestHelper helper) {
        int x = 0;
        for (String block : List.of(
                "mekanismgenerators:wind_generator", "mekanismgenerators:solar_generator", "powah:solar_panel_starter",
                "powah:magmator_starter", "powah:reactor_starter", "powah:thermo_generator_starter")) {
            RealMachine machine = RealMachine.place(helper, 3 * x++, block);
            machine.check(0, false, "at any time");
        }
        RealMachine magmator = RealMachine.place(helper, 20, "powah:magmator_starter");
        helper.assertTrue(magmator.fill(magmator.pos, "minecraft:lava", 1_000), "the magmator takes no lava");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(magmator.saved().getBoolean("burning"), "the magmator must run: " + magmator.saved());
            magmator.check(0, false, "with lava");
            helper.succeed();
        });
    }

    /** All sizes of the coal generator of Powah. */
    @GameTest(template = TEMPLATE, batch = "real_furnator", timeoutTicks = 400)
    public static void furnator(GameTestHelper helper) {
        Map<String, Integer> expected = new LinkedHashMap<>();
        expected.put("starter", 1);
        expected.put("basic", 2);
        expected.put("hardened", 4);
        expected.put("blazing", 6);
        expected.put("niotic", 8);
        expected.put("spirited", 12);
        expected.put("nitro", 16);
        Map<RealMachine, Integer> machines = new LinkedHashMap<>();
        expected.forEach((size, smoke) -> {
            RealMachine machine = RealMachine.place(helper, 2 * machines.size(), "powah:furnator_" + size);
            machine.check(0, false, "without fuel");
            machine.insert("minecraft:coal_block", 64);
            machines.put(machine, smoke);
        });
        helper.runAfterDelay(20, () -> {
            machines.forEach((machine, smoke) -> machine.check(smoke, false, "with coal"));
            helper.succeed();
        });
    }

    /** Needs a capacitor to do anything with its fire. */
    @GameTest(template = TEMPLATE, batch = "real_stirlingGenerator", timeoutTicks = 400)
    public static void stirlingGenerator(GameTestHelper helper) {
        RealMachine machine = RealMachine.place(helper, "enderio:stirling_generator");
        machine.check(0, false, "without fuel");
        machine.load("{Items: {Size: 2, Items: ["
                + "{Slot: 0, count: 1, id: \"minecraft:coal\"}, {Slot: 1, count: 1, id: \"enderio:basic_capacitor\"}]}}");
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(machine.shown("powered"), "true", "powered, " + machine.saved());
            machine.check(2, true, "with coal");
            helper.succeed();
        });
    }

    /** It burns without a network too, only slower. */
    @GameTest(template = TEMPLATE, batch = "real_vibrationChamber", timeoutTicks = 400)
    public static void vibrationChamber(GameTestHelper helper) {
        RealMachine machine = RealMachine.place(helper, "ae2:vibration_chamber");
        machine.check(0, false, "without fuel");
        machine.insert("minecraft:coal", 8);
        helper.runAfterDelay(40, () -> {
            helper.assertValueEqual(machine.shown("active"), "true", "active, " + machine.saved());
            machine.check(4, true, "with coal");
            helper.succeed();
        });
    }

    /** Each kind while it smelts with coal. */
    @GameTest(template = TEMPLATE, batch = "real_ironFurnacesWithFuel", timeoutTicks = 400)
    public static void ironFurnacesWithFuel(GameTestHelper helper) {
        Map<String, Double> expected = new LinkedHashMap<>();
        for (String entry : List.of(
                "copper 1.1", "iron 1.3", "silver 1.4", "gold 1.7", "diamond 2.5", "emerald 5", "crystal 5", "obsidian 8", "netherite 8",
                "million 8", "allthemodium 8", "vibranium 8", "unobtainium 8")) {
            expected.put(entry.split(" ")[0], Double.valueOf(entry.split(" ")[1]));
        }
        Map<RealMachine, Double> machines = new LinkedHashMap<>();
        expected.forEach((kind, smoke) -> {
            RealMachine machine = RealMachine.place(helper, 2 * machines.size(), "ironfurnaces:" + kind + "_furnace");
            machine.check(0, false, "without fuel");
            machine.put(0, RealMachine.item("minecraft:raw_iron", 64));
            machine.put(1, RealMachine.item("minecraft:coal_block", 64));
            machines.put(machine, smoke);
        });
        helper.runAfterDelay(10, () -> {
            machines.forEach((machine, smoke) -> machine.check(smoke, true, "with coal, " + machine.saved()));
            helper.succeed();
        });
    }

    /** As a generator it burns fuel, as a factory or with a wireless heater it needs electricity. */
    @GameTest(template = TEMPLATE, batch = "real_ironFurnacesInOtherModes", timeoutTicks = 400)
    public static void ironFurnacesInOtherModes(GameTestHelper helper) {
        RealMachine generator = RealMachine.place(helper, "ironfurnaces:iron_furnace");
        generator.put(5, RealMachine.item("ironfurnaces:augment_generator", 1));
        RealMachine factory = RealMachine.place(helper, 3, "ironfurnaces:iron_furnace");
        factory.put(5, RealMachine.item("ironfurnaces:augment_factory", 1));
        RealMachine heated = RealMachine.place(helper, 6, "ironfurnaces:iron_furnace");
        RealMachine heater = RealMachine.place(helper, 9, "ironfurnaces:heater");
        helper.runAfterDelay(5, () -> { // because they throw out what they have when an upgrade changes
            generator.put(6, RealMachine.item("minecraft:coal", 1));
            factory.charge(50_000);
            for (int slot = 7; slot < 13; slot++) {
                factory.put(slot, RealMachine.item("minecraft:raw_iron", 16));
            }
            heater.charge(100_000);
            ItemStack link = RealMachine.item("ironfurnaces:item_heater", 1);
            CompoundTag target = new CompoundTag();
            target.putInt("HeaterPosX", heater.pos.getX());
            target.putInt("HeaterPosY", heater.pos.getY());
            target.putInt("HeaterPosZ", heater.pos.getZ());
            link.set(DataComponents.CUSTOM_DATA, CustomData.of(target));
            heated.put(0, RealMachine.item("minecraft:raw_iron", 16));
            heated.put(1, link);
        });
        helper.runAfterDelay(25, () -> {
            for (RealMachine machine : List.of(generator, factory, heated)) {
                helper.assertValueEqual(machine.shown("lit"), "true", "lit, " + machine.saved());
            }
            generator.check(1.3, true, "as a generator");
            factory.check(0, true, "as a factory");
            heated.check(0, true, "with a wireless heater");
            helper.succeed();
        });
    }

    /** It lights an ordinary furnace with electricity. */
    @GameTest(template = TEMPLATE, batch = "real_externalHeater", timeoutTicks = 400)
    public static void externalHeater(GameTestHelper helper) {
        RealMachine furnace = RealMachine.place(helper, "minecraft:furnace");
        RealMachine heater = RealMachine.place(helper, 1, "immersiveengineering:furnace_heater", "facing=up");
        RealMachine alone = RealMachine.place(helper, 5, "minecraft:furnace");
        heater.check(0, false, "without energy");
        for (RealMachine each : List.of(furnace, alone)) {
            each.put(0, RealMachine.item("minecraft:raw_iron", 16));
        }
        alone.put(1, RealMachine.item("minecraft:coal", 1));
        heater.charge(100_000);
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(furnace.shown("lit"), "true", "the furnace must be lit");
            helper.assertValueEqual(heater.shown("active"), "true", "the heater must run");
            furnace.check(0, true, "beside an electric heater");
            heater.check(0, true, "running");
            alone.check(1, true, "with coal");
            helper.succeed();
        });
    }

    /** One oven gives off smoke once, not once per block. */
    @GameTest(template = TEMPLATE, batch = "real_cokeOven", timeoutTicks = 400)
    public static void cokeOven(GameTestHelper helper) {
        Multiblock oven = Multiblock.build(helper, "multiblocks/coke_oven");
        oven.assertSmoke(0, false, "without anything in it");
        oven.master.insert("minecraft:coal", 1);
        helper.runAfterDelay(30, () -> {
            oven.assertSmoke(1, true, "running");
            helper.succeed();
        });
    }

    /** Burns fuel. */
    @GameTest(template = TEMPLATE, batch = "real_alloySmelter", timeoutTicks = 400)
    public static void alloySmelter(GameTestHelper helper) {
        Multiblock oven = Multiblock.build(helper, "multiblocks/alloy_smelter");
        oven.assertSmoke(0, false, "without anything in it");
        oven.master.load("{componentNBT: [{inventory: {Size: 4, Items: [{Slot: 0, count: 8, id: \"minecraft:copper_ingot\"}, "
                + "{Slot: 1, count: 8, id: \"immersiveengineering:ingot_nickel\"}, {Slot: 2, count: 1, id: \"minecraft:coal\"}]}}]}");
        helper.runAfterDelay(30, () -> {
            oven.assertSmoke(2, true, "running");
            helper.succeed();
        });
    }

    /** Burns coke. */
    @GameTest(template = TEMPLATE, batch = "real_blastFurnace", timeoutTicks = 400)
    public static void blastFurnace(GameTestHelper helper) {
        Multiblock oven = Multiblock.build(helper, "multiblocks/blast_furnace");
        oven.assertSmoke(0, false, "without anything in it");
        oven.master.load("{componentNBT: [{inventory: {Size: 4, Items: [{Slot: 0, count: 8, id: \"minecraft:iron_ingot\"}, "
                + "{Slot: 1, count: 1, id: \"immersiveengineering:coal_coke\"}]}}]}");
        helper.runAfterDelay(30, () -> {
            oven.assertSmoke(2, true, "running");
            helper.succeed();
        });
    }

    /** The same, but faster. */
    @GameTest(template = TEMPLATE, batch = "real_improvedBlastFurnace", timeoutTicks = 400)
    public static void improvedBlastFurnace(GameTestHelper helper) {
        Multiblock oven = Multiblock.build(helper, "multiblocks/improved_blast_furnace");
        oven.assertSmoke(0, false, "without anything in it");
        oven.insertAnywhere("minecraft:iron_ingot", 8);
        oven.insertAnywhere("immersiveengineering:coal_coke", 1);
        helper.runAfterDelay(30, () -> {
            oven.assertSmoke(4, true, "running");
            helper.succeed();
        });
    }

    /** Only its saved data show that it runs. */
    @GameTest(template = TEMPLATE, batch = "real_dieselGenerator", timeoutTicks = 400)
    public static void dieselGenerator(GameTestHelper helper) {
        Multiblock generator = Multiblock.build(helper, "multiblocks/diesel_generator");
        generator.assertSmoke(0, false, "without fuel");
        helper.assertTrue(generator.parts.stream().anyMatch(part -> generator.master.fill(part, "immersiveengineering:creosote", 4_000)), "takes no fuel");
        // Without somebody who takes the energy, it does not run.
        int outputs = 0;
        for (BlockPos part : generator.parts) {
            BlockPos above = part.above();
            if (helper.getLevel().isEmptyBlock(above)) {
                helper.getLevel().setBlockAndUpdate(above, RealMachine.state("powah:energy_cell_nitro"));
                outputs++;
            }
        }
        helper.assertTrue(outputs > 2, "places for energy cells: " + outputs);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(generator.master.saved().getBoolean("active"), "must run: " + generator.master.saved());
            generator.assertSmoke(8, false, "running");
            helper.succeed();
        });
    }
}
