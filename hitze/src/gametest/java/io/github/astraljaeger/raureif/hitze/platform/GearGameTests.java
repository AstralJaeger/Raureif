package io.github.astraljaeger.raureif.hitze.platform;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ComfortRangeEvent;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.MenuConstructor;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.neoforged.neoforge.common.conditions.ConditionalOps;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.datamaps.DataMapFile;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/** What armour and linings do for a player, and what happens to a lining in the rest of the game. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class GearGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "gear";

    private GearGameTests() {}

    private static ComfortRange range(ServerPlayer player) {
        return ExposureApi.get().comfortRange(player);
    }

    /** The sets of the wiki. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void everythingWornAddsUp(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Map<String, ComfortRange> iron = new LinkedHashMap<>();
            iron.put("", new ComfortRange(0, 32));
            iron.put("w", new ComfortRange(-3, 31));
            iron.put("-w-w", new ComfortRange(-6, 30));
            iron.put("wwww", new ComfortRange(-12, 28));
            iron.put("c", new ComfortRange(1, 35));
            iron.put("cc", new ComfortRange(2, 38));
            iron.put("cccc", new ComfortRange(4, 44));
            iron.put("wwcc", new ComfortRange(-4, 36));
            iron.forEach((linings, expected) -> {
                session.wear(player, TestGear.set(TestGear.IRON, linings));
                helper.assertValueEqual(range(player), expected, "iron with " + linings);
            });
            session.wear(player, TestGear.set(TestGear.LEATHER, ""));
            helper.assertValueEqual(range(player), new ComfortRange(-4, 32), "leather");
            session.wear(player, TestGear.set(TestGear.LEATHER, "wwww"));
            helper.assertValueEqual(range(player), new ComfortRange(-16, 28), "leather with warm linings");
            session.wear(player);
            helper.assertValueEqual(range(player), new ComfortRange(0, 32), "at once without it");
            // Only what is worn.
            ItemStack warm = TestGear.set(TestGear.LEATHER, "w")[0];
            for (int slot = 0; slot < 36; slot++) {
                player.getInventory().setItem(slot, warm.copy());
            }
            player.setItemSlot(EquipmentSlot.OFFHAND, warm.copy());
            helper.assertValueEqual(range(player), new ComfortRange(0, 32), "in the hands and the inventory");
        }
        helper.succeed();
    }

    /** Both limits are comfortable, and beyond them it is as before, only with fewer degrees. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void gearChangesTheExposure(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            // Linings, temperature, exposure after 10 seconds
            Object[][] cases = {
                {"wwww", -12f, 0f}, {"wwww", -18f, -3f}, {"wwww", 28f, 0f}, {"wwww", 36f, 4f},
                {"cccc", 44f, 0f}, {"cccc", 60f, 8f}, {"cccc", 4f, 0f}, {"cccc", -2f, -3f},
                {"", -12f, -6f}, {"", 36f, 2f}, {"", 0f, 0f}, {"", 32f, 0f},
            };
            for (Object[] each : cases) {
                session.expose(player, 0);
                session.wear(player, TestGear.set(TestGear.IRON, (String) each[0]));
                TestClimate.fix((float) each[1]);
                session.seconds(player, 10);
                session.assertExposure(player, (float) each[2], each[0] + " at " + each[1]);
            }
            // A heat source is enough for every set, and never makes it too hot.
            session.set(session.at(4, 0, 8), Blocks.CAMPFIRE.defaultBlockState());
            TestClimate.fix(-60f);
            for (String linings : List.of("", "cccc", "wwww", "wcwc")) {
                session.expose(player, 0);
                session.wear(player, TestGear.set(TestGear.IRON, linings));
                session.seconds(player, 10);
                session.assertExposure(player, 0, "at a campfire with " + linings);
            }
        }
        helper.succeed();
    }

    /** Mods can do nonsense. A player must never be harmed by it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void eventOfOtherMods(GameTestHelper helper) {
        float[] degrees = new float[2];
        int[] calls = {0};
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            session.listen(ComfortRangeEvent.class, event -> {
                calls[0]++;
                helper.assertTrue(event.getPlayer() == player, "player of the event");
                event.addColdProtection(degrees[0]);
                event.addHeatProtection(degrees[1]);
            });
            float max = Float.MAX_VALUE;
            float infinite = Float.POSITIVE_INFINITY;
            float[][] cases = {
                // Against cold, against heat, and the range together with four warm linings
                {0, 0, -12, 28}, {5, 7, -17, 35}, {0.5f, 0.25f, -12.5f, 28.25f}, {-5, -7, -7, 21},
                {Float.NaN, Float.NaN, -12, 28}, {infinite, infinite, -12, 28}, {-infinite, -infinite, -12, 28},
                {max, max, -100, 100}, {-max, -max, 15, 15}, {-1_000, 1_000, 15, 100}, {1_000, -1_000, -100, 15},
            };
            session.wear(player, TestGear.set(TestGear.IRON, "wwww"));
            for (float[] each : cases) {
                degrees[0] = each[0];
                degrees[1] = each[1];
                String name = "with " + each[0] + " and " + each[1];
                helper.assertValueEqual(range(player), new ComfortRange(each[2], each[3]), name);
                session.expose(player, 0);
                TestClimate.fix(15f);
                session.seconds(player, 5);
                session.assertExposure(player, 0, "at 15 degrees, " + name);
                TestClimate.fix(each[2] - 10);
                session.seconds(player, 2);
                session.assertExposure(player, -1, "10 degrees too cold, " + name);
                helper.assertFalse(session.run(player, "raureif warmth").isEmpty(), "command, " + name);
            }
            // Two that cancel each other out must not leave something that is not a number. Next to such sums, the
            // linings are too small to count.
            session.listen(ComfortRangeEvent.class, event -> {
                event.addColdProtection(-max);
                event.addColdProtection(-max);
                event.addHeatProtection(max);
            });
            degrees[0] = max;
            degrees[1] = -max;
            helper.assertValueEqual(range(player), new ComfortRange(15, 32), "with two mods");

            degrees[0] = 0;
            degrees[1] = 0;
            session.expose(player, 0);
            calls[0] = 0;
            session.seconds(player, 60);
            helper.assertValueEqual(calls[0], 60, "calls in a minute");
            player.setGameMode(GameType.CREATIVE);
            calls[0] = 0;
            session.seconds(player, 60);
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            player.setGameMode(GameType.SURVIVAL);
            session.seconds(player, 60);
            helper.assertValueEqual(range(player), new ComfortRange(0, 32), "while switched off");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
            session.switchRaureifOff();
            session.seconds(player, 60);
            helper.assertValueEqual(range(player), new ComfortRange(0, 32), "while Raureif is off");
            helper.assertValueEqual(calls[0], 0, "calls without a reason");
        }
        helper.succeed();
    }

    /** Only the server decides, and only what it sends is shown. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void clientsHearWhatTheyCanStand(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            session.seconds(player, 60);
            helper.assertValueEqual(session.sentComfort(player), List.of("0 to 32"), "once after joining");
            session.wear(player, TestGear.set(TestGear.IRON, "wwww"));
            session.seconds(player, 60);
            helper.assertValueEqual(session.sentComfort(player), List.of("-12 to 28"), "once with warm linings");
            player.setGameMode(GameType.CREATIVE);
            session.seconds(player, 60);
            helper.assertValueEqual(session.sentComfort(player), List.of("none"), "in Creative");
            player.setGameMode(GameType.SURVIVAL);
            session.seconds(player, 60);
            helper.assertValueEqual(session.sentComfort(player), List.of("-12 to 28"), "back in Survival");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF);
            session.ticks(player, 1);
            helper.assertValueEqual(session.sentComfort(player), List.of("off"), "at once when switched off");
            session.override(HitzeConfig.MODE, HitzeConfig.Mode.AUTO);
            session.seconds(player, 1);
            session.sentComfort(player);
            session.later(session::removeItems);
            player.hurt(player.damageSources().genericKill(), Float.MAX_VALUE);
            session.ticks(player, 1);
            helper.assertValueEqual(session.sentComfort(player), List.of("none"), "when dead");
            player = session.respawn(player, false);
            session.seconds(player, 1);
            helper.assertValueEqual(
                    session.sentComfort(player), List.of("0 to 32"), "also in the first 5 minutes after a respawn");
            // Never better than it is.
            session.listen(ComfortRangeEvent.class, event -> {
                event.addColdProtection(2.5f);
                event.addHeatProtection(2.5f);
            });
            session.seconds(player, 1);
            helper.assertValueEqual(session.sentComfort(player), List.of("-2 to 34"), "rounded");
            TestClimate.fix(34.5f);
            helper.assertValueEqual(
                    session.run(player, "raureif warmth").getFirst(),
                    Component.translatable("commands.raureif_hitze.warmth.here", 34, 34, -2, 34),
                    "at the edge");
            ServerPlayer other = session.joinForTheFirstTime(false);
            session.seconds(other, 10);
            helper.assertValueEqual(session.sentComfort(other), List.of(), "without the mod on the client");
        }
        try (PlayerSession session = new PlayerSession(helper)) {
            session.switchRaureifOff();
            ServerPlayer player = session.join();
            session.seconds(player, 60);
            helper.assertValueEqual(session.sentComfort(player), List.of("off"), "while Raureif is off");
        }
        helper.succeed();
    }

    private static List<String> tooltip(ItemStack stack, boolean counts) {
        return ProtectionTexts.lines(stack, counts).stream()
                .map(line -> line.getStyle().getColor() + " " + line.getString())
                .toList();
    }

    /** No promise while it would do nothing. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void tooltipsPromiseNothingInVain(GameTestHelper helper) {
        ComfortPayload before = ClientComfort.current();
        try {
            helper.assertFalse(before.counts(), "before the server has sent anything");
            for (ComfortPayload payload : List.of(
                    ComfortPayload.NONE, ComfortPayload.OFF, ComfortPayload.of(new ComfortRange(-100, 100)),
                    ComfortPayload.of(new ComfortRange(-12, 28)))) {
                FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
                ComfortPayload.STREAM_CODEC.encode(buffer, payload);
                helper.assertValueEqual(buffer.readableBytes(), 3, "bytes");
                ClientComfort.accept(ComfortPayload.STREAM_CODEC.decode(buffer));
                helper.assertValueEqual(ClientComfort.current(), payload, "received");
            }
            ClientComfort.clear();
            helper.assertFalse(ClientComfort.current().counts(), "after leaving");
        } finally {
            ClientComfort.accept(before);
        }
        String warm = "gray " + Linings.WARM.get().getDescription().getString();
        String cool = "gray " + Linings.COOL.get().getDescription().getString();
        String cold = "protection.raureif_hitze.cold";
        String heat = "protection.raureif_hitze.heat";
        ItemStack[] leather = TestGear.set(TestGear.LEATHER, "wc");
        ItemStack[] iron = TestGear.set(TestGear.IRON, "wc");
        Map<ItemStack, List<String>> degrees = new LinkedHashMap<>();
        degrees.put(leather[0], List.of(warm, line("blue", cold, "+4"), line("red", heat, "-1")));
        degrees.put(leather[1], List.of(cool, line("blue", heat, "+3")));
        degrees.put(leather[2], List.of(line("blue", cold, "+1")));
        degrees.put(iron[0], List.of(warm, line("blue", cold, "+3"), line("red", heat, "-1")));
        degrees.put(iron[1], List.of(cool, line("red", cold, "-1"), line("blue", heat, "+3")));
        degrees.put(iron[2], List.of());
        degrees.put(new ItemStack(Linings.WARM.get()), List.of(line("blue", cold, "+3"), line("red", heat, "-1")));
        degrees.put(new ItemStack(Items.STONE), List.of());
        degrees.forEach((stack, expected) -> {
            helper.assertValueEqual(tooltip(stack, true), expected, "tooltip of " + stack);
            helper.assertValueEqual(
                    tooltip(stack, false),
                    expected.stream().filter(line -> line.startsWith("gray")).toList(),
                    "tooltip where it does nothing, of " + stack);
        });
        helper.succeed();
    }

    private static String line(String color, String key, String degrees) {
        return color + " " + Component.translatable(key, degrees).getString();
    }

    /** From a mod or a datapack that is gone. It comes back together with it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void unknownLiningIsKept(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            var registries = session.level.registryAccess();
            ServerPlayer player = session.join();
            for (String id : List.of("othermod:gone_lining", "minecraft:stone", "minecraft:air")) {
                ItemStack armour = new ItemStack(Items.IRON_CHESTPLATE);
                armour.set(Linings.COMPONENT, ResourceLocation.parse(id));
                session.wear(player, ItemStack.EMPTY, armour);
                helper.assertValueEqual(range(player), new ComfortRange(0, 32), "protection of " + id);
                session.seconds(player, 5);
                helper.assertTrue(
                        ProtectionTexts.lines(armour, true).size() <= 1, "no degrees in the tooltip of " + id);
                ItemStack loaded = ItemStack.parse(registries, armour.save(registries)).orElseThrow();
                helper.assertTrue(ItemStack.matches(loaded, armour), "saved and loaded, " + id);
                RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
                ItemStack.STREAM_CODEC.encode(buffer, armour);
                helper.assertTrue(ItemStack.matches(ItemStack.STREAM_CODEC.decode(buffer), armour), "sent, " + id);
                CompoundTag saved = player.saveWithoutId(new CompoundTag());
                session.wear(player);
                player.load(saved);
                helper.assertTrue(
                        ItemStack.matches(player.getItemBySlot(EquipmentSlot.CHEST), armour), "worn after a login, " + id);
            }
            // Damaged data costs the lining, but never the armour.
            CompoundTag saved = (CompoundTag) TestGear.set(TestGear.IRON, "-w")[1].save(registries);
            saved.getCompound("components").putString("raureif_hitze:lining", "Not an ID!");
            saved.getCompound("components").putInt("minecraft:damage", 9);
            ItemStack loaded = ItemStack.parse(registries, saved).orElseThrow();
            helper.assertTrue(loaded.is(Items.IRON_CHESTPLATE), "damaged data");
            helper.assertValueEqual(loaded.getDamageValue(), 9, "the rest of damaged data");
            helper.assertFalse(loaded.has(Linings.COMPONENT), "lining of damaged data");
        }
        helper.succeed();
    }

    private static ItemStack take(ServerPlayer player, MenuConstructor constructor, ItemStack... input) {
        AbstractContainerMenu menu = constructor.createMenu(1, player.getInventory(), player);
        for (int slot = 0; slot < input.length; slot++) {
            menu.getSlot(slot).set(input[slot].copy());
        }
        return menu.getSlot(2).getItem();
    }

    private static void assertLining(GameTestHelper helper, ItemStack stack, Item lining, String name) {
        helper.assertFalse(stack.isEmpty(), "result, " + name);
        ResourceLocation expected = lining == null ? null : BuiltInRegistries.ITEM.getKey(lining);
        helper.assertTrue(
                Objects.equals(stack.get(Linings.COMPONENT), expected),
                "lining, " + name + ": " + stack.get(Linings.COMPONENT));
    }

    /** The table of the wiki: what survives, and what does not. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void whatHappensToALining(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            var registries = session.level.registryAccess();
            Item warm = Linings.WARM.get();
            Item cool = Linings.COOL.get();
            ItemStack worn = TestGear.set(TestGear.IRON, "-w")[1];
            worn.setDamageValue(200);
            ItemStack second = TestGear.lined(new ItemStack(Items.IRON_CHESTPLATE), cool);
            second.setDamageValue(200);
            ItemStack plain = new ItemStack(Items.IRON_CHESTPLATE);
            plain.setDamageValue(200);

            MenuConstructor grindstone = (id, inventory, who) -> new GrindstoneMenu(id, inventory, ContainerLevelAccess.NULL);
            assertLining(helper, take(player, grindstone, worn, second), warm, "two in a grindstone");
            assertLining(helper, take(player, grindstone, plain, second), null, "second one in a grindstone");
            ItemStack enchanted = worn.copy();
            enchanted.enchant(
                    registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.PROTECTION), 1);
            assertLining(helper, take(player, grindstone, enchanted), warm, "disenchanted");

            player.giveExperienceLevels(100);
            MenuConstructor anvil = (id, inventory, who) -> new AnvilMenu(id, inventory, ContainerLevelAccess.NULL);
            assertLining(helper, take(player, anvil, worn, second), warm, "two in an anvil");
            assertLining(helper, take(player, anvil, plain, second), null, "second one in an anvil");
            assertLining(helper, take(player, anvil, worn, new ItemStack(Items.IRON_INGOT)), warm, "repaired with iron");
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            var stored = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
            stored.set(registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.MENDING), 1);
            book.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
            assertLining(helper, take(player, anvil, worn, book), warm, "enchanted with a book");

            CraftingInput merged = CraftingInput.of(2, 1, List.of(worn, second));
            ItemStack repaired = session.level
                    .getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, merged, session.level)
                    .orElseThrow()
                    .value()
                    .assemble(merged, registries);
            assertLining(helper, repaired, null, "two in the crafting grid");
            ItemStack leather = TestGear.set(TestGear.LEATHER, "-w")[1];
            CraftingInput dyed = CraftingInput.of(2, 1, List.of(leather, new ItemStack(Items.RED_DYE)));
            ItemStack red = session.level
                    .getRecipeManager()
                    .getRecipeFor(RecipeType.CRAFTING, dyed, session.level)
                    .orElseThrow()
                    .value()
                    .assemble(dyed, registries);
            assertLining(helper, red, warm, "dyed");
            helper.assertTrue(red.has(DataComponents.DYED_COLOR), "the test needs a dyed one");

            var enchanting = new EnchantmentMenu(
                    1, player.getInventory(), ContainerLevelAccess.create(session.level, session.at(8, 0, 8)));
            enchanting.getSlot(0).set(TestGear.set(TestGear.IRON, "-w")[1]);
            enchanting.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 3));
            enchanting.clickMenuButton(player, 2);
            helper.assertTrue(enchanting.getSlot(0).getItem().isEnchanted(), "the test needs an enchanting table");
            assertLining(helper, enchanting.getSlot(0).getItem(), warm, "enchanted at a table");

            ItemStack mending = worn.copy();
            mending.enchant(registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.MENDING), 1);
            session.wear(player, ItemStack.EMPTY, mending);
            player.takeXpDelay = 0;
            ExperienceOrb orb = new ExperienceOrb(session.level, player.getX(), player.getY(), player.getZ(), 10);
            orb.playerTouch(player);
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).getDamageValue() < 200, "the test needs Mending");
            assertLining(helper, player.getItemBySlot(EquipmentSlot.CHEST), warm, "repaired by Mending");
            session.wear(player);

            BlockPos pos = session.at(4, 0, 4);
            var dispenser = Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.SOUTH);
            ArmorStand stand = EntityType.ARMOR_STAND.create(session.level);
            stand.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
            session.level.addFreshEntity(stand);
            session.later(stand::discard);
            helper.assertTrue(
                    ArmorItem.dispenseArmor(new BlockSource(session.level, pos, dispenser, null), worn.copy()),
                    "the test needs a dispenser that works");
            assertLining(helper, stand.getItemBySlot(EquipmentSlot.CHEST), warm, "from a dispenser");

            ItemFrame frame = new ItemFrame(session.level, pos, Direction.NORTH);
            frame.setItem(worn.copy());
            CompoundTag saved = frame.saveWithoutId(new CompoundTag());
            ItemFrame loaded = new ItemFrame(session.level, pos, Direction.NORTH);
            loaded.load(saved);
            assertLining(helper, loaded.getItem(), warm, "in an item frame");

            // Different linings must not end up in one stack.
            ItemStack stack = new ItemStack(TestGear.STACKABLE.get());
            helper.assertFalse(
                    ItemStack.isSameItemSameComponents(TestGear.lined(stack, warm), TestGear.lined(stack, cool)),
                    "different linings are different");
            helper.assertTrue(
                    ItemStack.isSameItemSameComponents(TestGear.lined(stack, warm), TestGear.lined(stack, warm)),
                    "the same linings are the same");
        }
        helper.succeed();
    }

    /** With a real villager, also after it was saved: it takes a lined piece like any other, and sells one with its lining. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void tradingALinedPiece(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Item warm = Linings.WARM.get();
            ItemStack lined = TestGear.lined(new ItemStack(Items.IRON_CHESTPLATE), warm);
            MerchantOffers offers = new MerchantOffers();
            offers.add(new MerchantOffer(new ItemCost(Items.IRON_CHESTPLATE), new ItemStack(Items.EMERALD, 3), 9, 1, 0));
            offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 5), lined.copy(), 9, 1, 0));
            Villager before = EntityType.VILLAGER.create(session.level);
            before.setVillagerData(before.getVillagerData().setProfession(VillagerProfession.ARMORER));
            before.setOffers(offers);
            CompoundTag saved = before.saveWithoutId(new CompoundTag());
            Villager trader = EntityType.VILLAGER.create(session.level);
            trader.load(saved);
            trader.setPos(player.position());
            helper.assertValueEqual(trader.getOffers().size(), 2, "offers after loading");
            trader.setTradingPlayer(player);
            MerchantMenu menu = new MerchantMenu(1, player.getInventory(), trader);

            menu.getSlot(0).set(lined.copy());
            helper.assertTrue(menu.getSlot(2).getItem().is(Items.EMERALD), "the trader takes a lined piece");
            menu.clicked(2, 0, ClickType.PICKUP, player);
            helper.assertTrue(menu.getCarried().is(Items.EMERALD) && menu.getSlot(0).getItem().isEmpty(), "the piece is sold");
            menu.setCarried(ItemStack.EMPTY);

            menu.setSelectionHint(1);
            menu.getSlot(0).set(new ItemStack(Items.EMERALD, 5));
            menu.clicked(2, 0, ClickType.PICKUP, player);
            assertLining(helper, menu.getCarried(), warm, "bought from a villager");
            menu.setCarried(ItemStack.EMPTY);
            // Each trade gives experience
            session.level
                    .getEntitiesOfClass(ExperienceOrb.class, trader.getBoundingBox().inflate(3))
                    .forEach(ExperienceOrb::discard);
        }
        helper.succeed();
    }

    private static ItemStack empty(Supplier<ArmorItem> item) {
        ItemStack stack = new ItemStack(item.get());
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Empty"));
        return stack;
    }

    /** By data alone, for every item that has energy for NeoForge. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void poweredArmourNeedsEnergy(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            ItemStack suit = new ItemStack(TestGear.POWERED.get());
            session.wear(player, suit);
            helper.assertValueEqual(range(player), new ComfortRange(-9, 39), "with energy");
            suit.set(DataComponents.CUSTOM_NAME, Component.literal("Empty"));
            helper.assertValueEqual(range(player), new ComfortRange(0, 32), "at once without energy");
            session.wear(player, TestGear.lined(suit, Linings.WARM.get()));
            helper.assertValueEqual(range(player), new ComfortRange(-3, 31), "a lining needs no energy");
            session.wear(player, new ItemStack(TestGear.STACKABLE.get()));
            helper.assertValueEqual(range(player), new ComfortRange(0, 32), "an item that cannot have energy at all");

            session.override(HitzeConfig.IGNORED_MODS, List.of(HitzeMod.ID));
            session.wear(player, TestGear.lined(new ItemStack(TestGear.POWERED.get()), Linings.WARM.get()));
            helper.assertValueEqual(range(player), new ComfortRange(-3, 31), "an ignored mod, whose lining still counts");
            session.wear(player, new ItemStack(Items.LEATHER_HELMET));
            helper.assertValueEqual(range(player), new ComfortRange(-1, 32), "a mod that is not ignored");
        }
        helper.succeed();
    }

    /** It is asked again, because another one of the kind could work, but the log says it once. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void armourThatFailsDoesNotProtect(GameTestHelper helper) {
        List<String> lines = new ArrayList<>();
        AbstractAppender log = new AbstractAppender("raureif-hitze-test", null, null, true, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                lines.add(event.getMessage().getFormattedMessage());
            }
        };
        Logger logger = (Logger) LogManager.getLogger(Protection.class.getName());
        log.start();
        logger.addAppender(log);
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            int before = TestGear.timesAsked;
            session.wear(player, new ItemStack(TestGear.POWERED.get()), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(TestGear.BROKEN.get()));
            helper.assertValueEqual(range(player), new ComfortRange(-9, 39), "only what works");
            range(player);
            helper.assertTrue(TestGear.timesAsked > before + 1, "the test needs armour that is asked several times");
            // None if another test had it first.
            helper.assertTrue(lines.size() <= 1, "messages: " + lines);
        } finally {
            logger.removeAppender(log);
            log.stop();
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void playersAreToldThatEnergyIsMissing(GameTestHelper helper) {
        List<Component> full = ProtectionTexts.lines(new ItemStack(TestGear.POWERED.get()), true);
        helper.assertValueEqual(
                full.stream().map(GearGameTests::key).toList(),
                List.of("protection.raureif_hitze.needs_energy", "protection.raureif_hitze.cold", "protection.raureif_hitze.heat"),
                "tooltip with energy");
        ItemStack out = TestGear.lined(empty(TestGear.POWERED), Linings.WARM.get());
        helper.assertValueEqual(
                ProtectionTexts.lines(out, true).stream().map(GearGameTests::key).toList(),
                List.of(
                        "item.raureif_hitze.warm_lining",
                        "protection.raureif_hitze.no_energy",
                        "protection.raureif_hitze.cold",
                        "protection.raureif_hitze.heat"),
                "tooltip without energy, only with what the lining does");
        helper.assertValueEqual(
                ProtectionTexts.lines(new ItemStack(Items.LEATHER_HELMET), true).size(), 1, "lines of armour that needs none");
        helper.assertValueEqual(ProtectionTexts.lines(empty(TestGear.POWERED), false), List.of(), "where nobody feels anything");
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            String line = "commands.raureif_hitze.warmth.no_energy";
            session.wear(player, new ItemStack(TestGear.POWERED.get()));
            helper.assertTrue(
                    session.run(player, "raureif warmth").stream().noneMatch(text -> key(text).equals(line)), "with energy");
            session.wear(player, empty(TestGear.POWERED));
            List<Component> answer = session.run(player, "raureif warmth");
            helper.assertTrue(
                    answer.stream().anyMatch(text -> key(text).equals(line) && text.getString().contains("Empty")),
                    "names it: " + answer);
        }
        helper.succeed();
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents contents ? contents.getKey() : text.getString();
    }

    /** ARM-4, and nothing else has protection of its own. The datapack of the tests adds one lining. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void valuesOfTheGame(GameTestHelper helper) {
        Map<Item, Protection> expected = new LinkedHashMap<>();
        expected.put(Linings.WARM.get(), new Protection(3, -1));
        expected.put(Linings.COOL.get(), new Protection(-1, 3));
        expected.put(Items.PHANTOM_MEMBRANE, new Protection(2, 2));
        TestGear.LEATHER.forEach(item -> expected.put(item, new Protection(1, 0)));
        // From the datapack of the tests, and only while there is energy.
        expected.put(TestGear.POWERED.get(), new Protection(9, 7, true));
        for (Item item : BuiltInRegistries.ITEM) {
            helper.assertValueEqual(
                    Protection.of(new ItemStack(item)),
                    expected.getOrDefault(item, Protection.NONE),
                    "protection of " + item);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dataMapReadsAllForms(GameTestHelper helper) {
        Map<String, Protection> valid = new LinkedHashMap<>();
        valid.put("{}", Protection.NONE);
        // The game treats this as if it were left out.
        valid.put("{\"cold\": null}", Protection.NONE);
        valid.put("{\"cold\": 1}", new Protection(1, 0));
        valid.put("{\"heat\": -1.5}", new Protection(0, -1.5f));
        valid.put("{\"cold\": -100, \"heat\": 100}", new Protection(-100, 100));
        // Those of the wiki
        valid.put("{ \"cold\": 9, \"heat\": 7 }", new Protection(9, 7));
        valid.put("{ \"cold\": 2, \"heat\": 2 }", new Protection(2, 2));
        valid.put("{ \"cold\": 9, \"heat\": 7, \"needs_energy\": true }", new Protection(9, 7, true));
        valid.put("{ \"cold\": 9, \"needs_energy\": false }", new Protection(9, 0));
        valid.forEach((json, expected) -> {
            Protection entry = parse(json).getOrThrow();
            helper.assertValueEqual(entry, expected, json);
            helper.assertValueEqual(
                    Protection.CODEC
                            .encodeStart(JsonOps.INSTANCE, entry)
                            .flatMap(written -> Protection.CODEC.parse(JsonOps.INSTANCE, written))
                            .getOrThrow(),
                    expected,
                    json + ", written and read again");
            for (String form : List.of(json, "{\"value\": " + json + ", \"replace\": true}")) {
                var file = parseFile(helper, form).getOrThrow();
                helper.assertValueEqual(
                        file.values().values().iterator().next().orElseThrow().carrier().value(), expected, form);
            }
        });
        helper.succeed();
    }

    /** With a message that says what is wrong. The game then logs it and skips the file. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void dataMapRejectsInvalidValues(GameTestHelper helper) {
        Map<String, String> invalid = new LinkedHashMap<>();
        invalid.put("3", "Not a JSON object");
        invalid.put("[3, 1]", "Not a JSON object");
        invalid.put("{\"cold\": \"much\"}", "Not a number");
        invalid.put("{\"cold\": [3]}", "Not a number");
        invalid.put("{\"cold\": NaN}", "NaN");
        invalid.put("{\"heat\": Infinity}", "Infinity");
        invalid.put("{\"heat\": -Infinity}", "Infinity");
        invalid.put("{\"heat\": 1e30}", "outside of range");
        invalid.put("{\"cold\": 100.5}", "outside of range");
        invalid.put("{\"cold\": 3, \"heat\": -101}", "outside of range");
        invalid.put("{\"cold\": 3, \"hot\": 3}", "Unknown fields [hot], only [cold, heat, needs_energy] exist");
        invalid.put("{\"cold\": 3, \"needs_energy\": 1}", "Not a boolean");
        invalid.put("{\"cold\": 3, \"needs_energy\": \"true\"}", "Not a boolean");
        invalid.forEach((json, message) -> {
            String error = parse(json).error().map(DataResult.Error::message).orElse("accepted");
            helper.assertTrue(error.contains(message), json + ": " + error);
            for (String entry : List.of(json, "{\"value\": " + json + ", \"replace\": true}")) {
                error = parseFile(helper, entry).error().map(DataResult.Error::message).orElse("accepted");
                helper.assertTrue(error.contains(message), "in a file, " + entry + ": " + error);
            }
        });
        helper.succeed();
    }

    private static DataResult<Protection> parse(String json) {
        return Protection.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    /** As the game reads it. */
    private static DataResult<DataMapFile<Protection, Item>> parseFile(GameTestHelper helper, String entry) {
        return DataMapFile.codec(Registries.ITEM, Protection.DATA_MAP)
                .parse(
                        new ConditionalOps<>(
                                helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE),
                                ICondition.IContext.EMPTY),
                        JsonParser.parseString("{\"values\": {\"minecraft:stone\": " + entry + "}}"));
    }
}
