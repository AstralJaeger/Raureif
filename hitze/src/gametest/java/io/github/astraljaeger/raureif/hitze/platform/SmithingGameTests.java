package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.serialization.JsonOps;
import io.github.astraljaeger.raureif.hitze.api.ComfortRange;
import io.github.astraljaeger.raureif.hitze.api.ExposureApi;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterials;
import net.minecraft.world.item.armortrim.TrimPatterns;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** Linings at a real smithing table, with the clicks of a player. No item may ever be doubled or lost. */
@GameTestHolder(HitzeMod.ID)
@PrefixGameTestTemplate(false)
public final class SmithingGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "smithing";

    private SmithingGameTests() {}

    private static final int TEMPLATE_SLOT = SmithingMenu.TEMPLATE_SLOT;
    private static final int ARMOUR = SmithingMenu.BASE_SLOT;
    private static final int LINING = SmithingMenu.ADDITIONAL_SLOT;
    private static final int RESULT = SmithingMenu.RESULT_SLOT;

    /** First slot of the hotbar in the menu: 4 slots of the table and 27 of the inventory come before. */
    private static final int HOTBAR = 4 + 27;

    /** As with a right click on the block. */
    private static SmithingMenu open(PlayerSession session, ServerPlayer player) {
        // Before the player leaves, who would drop what is still in the table.
        session.later(() -> {
            player.closeContainer();
            session.removeItems();
        });
        BlockPos table = session.at(8, 0, 10);
        session.set(table, Blocks.SMITHING_TABLE.defaultBlockState());
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, who) ->
                        new SmithingMenu(id, inventory, ContainerLevelAccess.create(session.level, table)),
                Component.empty()));
        return (SmithingMenu) player.containerMenu;
    }

    private static void click(ServerPlayer player, int slot, ClickType type) {
        player.containerMenu.clicked(slot, 0, type, player);
    }

    private static ItemStack result(ServerPlayer player) {
        return player.containerMenu.getSlot(RESULT).getItem();
    }

    /** Everything that exists, on the player, in the table and on the ground, but not what the table only offers. */
    private static int count(PlayerSession session, ServerPlayer player, Item item) {
        int count = player.containerMenu.getCarried().is(item) ? player.containerMenu.getCarried().getCount() : 0;
        count += player.getInventory().countItem(item);
        if (player.containerMenu instanceof SmithingMenu menu) {
            for (int slot = 0; slot < RESULT; slot++) {
                ItemStack stack = menu.getSlot(slot).getItem();
                count += stack.is(item) ? stack.getCount() : 0;
            }
        }
        for (ItemEntity entity : session.level.getEntitiesOfClass(
                ItemEntity.class, player.getBoundingBox().inflate(20))) {
            count += entity.getItem().is(item) ? entity.getItem().getCount() : 0;
        }
        return count;
    }

    private static ItemStack rich(PlayerSession session, Item item) {
        var registries = session.level.registryAccess();
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Old friend"));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag("othermod:charge", 7)));
        stack.set(DataComponents.REPAIR_COST, 3);
        stack.set(
                DataComponents.TRIM,
                new ArmorTrim(
                        registries.registryOrThrow(Registries.TRIM_MATERIAL).getHolderOrThrow(TrimMaterials.GOLD),
                        registries.registryOrThrow(Registries.TRIM_PATTERN).getHolderOrThrow(TrimPatterns.COAST)));
        stack.enchant(registries.registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.MENDING), 1);
        stack.setDamageValue(11);
        return stack;
    }

    private static CompoundTag tag(String key, int value) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(key, value);
        return tag;
    }

    private static void assertSame(GameTestHelper helper, ItemStack actual, ItemStack expected, String name) {
        helper.assertTrue(
                ItemStack.matches(actual, expected),
                name + ": " + actual + actual.getComponentsPatch() + ", not " + expected
                        + expected.getComponentsPatch());
    }

    /** ARM-2: the armour of the game, whatever is on it, and nothing else changes. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void everyArmourTakesALining(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            SmithingMenu menu = open(session, player);
            int armours = 0;
            for (Item item : BuiltInRegistries.ITEM) {
                if (!(item instanceof ArmorItem armour)
                        || !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft")) {
                    continue;
                }
                ItemStack stack = rich(session, item);
                boolean body = armour.getType() == ArmorItem.Type.BODY;
                helper.assertValueEqual(menu.getSlot(ARMOUR).mayPlace(stack), !body, "place for " + item);
                if (body) {
                    continue;
                }
                armours++;
                for (Item lining : List.of(Linings.WARM.get(), Linings.COOL.get())) {
                    menu.getSlot(ARMOUR).set(stack.copy());
                    menu.getSlot(LINING).set(new ItemStack(lining));
                    assertSame(helper, result(player), TestGear.lined(stack, lining), "result");
                }
            }
            helper.assertValueEqual(armours, 25, "kinds of armour");
            for (Item other : List.of(
                    Items.ELYTRA, Items.CARVED_PUMPKIN, Items.PLAYER_HEAD, Items.SHIELD, Items.SADDLE, Items.WHITE_WOOL)) {
                helper.assertFalse(menu.getSlot(ARMOUR).mayPlace(new ItemStack(other)), "place for " + other);
            }
        }
        helper.succeed();
    }

    /** ARM-3, and the same one again is not used up for nothing. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void newLiningReplacesTheOldOne(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            SmithingMenu menu = open(session, player);
            ItemStack plain = rich(session, Items.IRON_CHESTPLATE);
            ItemStack gone = plain.copy();
            gone.set(Linings.COMPONENT, ResourceLocation.parse("othermod:gone_lining"));
            for (ItemStack before : List.of(TestGear.lined(plain, Linings.WARM.get()), gone)) {
                menu.getSlot(ARMOUR).set(before.copy());
                menu.getSlot(LINING).set(new ItemStack(Linings.COOL.get(), 2));
                assertSame(helper, result(player), TestGear.lined(plain, Linings.COOL.get()), "with a cool one");
                click(player, RESULT, ClickType.PICKUP);
                helper.assertValueEqual(menu.getSlot(LINING).getItem().getCount(), 1, "linings left");
                helper.assertTrue(result(player).isEmpty(), "nothing left to offer");
                click(player, ARMOUR, ClickType.PICKUP);
                helper.assertTrue(result(player).isEmpty(), "the same lining again");
                helper.assertFalse(menu.getSlot(RESULT).mayPickup(player), "nothing to take");
                click(player, RESULT, ClickType.PICKUP);
                helper.assertValueEqual(menu.getSlot(LINING).getItem().getCount(), 1, "the lining is not used up");
                menu.setCarried(ItemStack.EMPTY);
            }
            // The table must not take a template away for nothing either.
            menu.getSlot(ARMOUR).set(plain.copy());
            menu.getSlot(TEMPLATE_SLOT).set(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
            helper.assertTrue(result(player).isEmpty(), "with a template");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void shiftClicksKeepAllItems(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            Item lining = Linings.WARM.get();
            SmithingMenu menu = open(session, player);
            ItemStack armour = rich(session, Items.DIAMOND_BOOTS);
            player.getInventory().setItem(0, armour.copy());
            player.getInventory().setItem(1, new ItemStack(lining, 5));
            click(player, HOTBAR + 1, ClickType.QUICK_MOVE);
            click(player, HOTBAR, ClickType.QUICK_MOVE);
            assertSame(helper, menu.getSlot(ARMOUR).getItem(), armour, "slot for armour");
            helper.assertValueEqual(menu.getSlot(LINING).getItem().getCount(), 5, "linings in their slot");
            helper.assertTrue(menu.getSlot(TEMPLATE_SLOT).getItem().isEmpty(), "no template");

            // Nowhere to put it: nothing may happen.
            for (int slot = 0; slot < 36; slot++) {
                player.getInventory().setItem(slot, new ItemStack(Items.STICK, 64));
            }
            click(player, RESULT, ClickType.QUICK_MOVE);
            assertSame(helper, menu.getSlot(ARMOUR).getItem(), armour, "armour with a full inventory");
            helper.assertValueEqual(menu.getSlot(LINING).getItem().getCount(), 5, "linings with a full inventory");
            // By hand it still works, and closing the table drops what does not fit.
            click(player, RESULT, ClickType.PICKUP);
            assertSame(helper, menu.getCarried(), TestGear.lined(armour, lining), "taken by hand");
            helper.assertValueEqual(count(session, player, Items.DIAMOND_BOOTS), 1, "boots");
            helper.assertValueEqual(count(session, player, lining), 4, "linings");
            player.closeContainer();
            helper.assertValueEqual(count(session, player, Items.DIAMOND_BOOTS), 1, "boots after closing");
            helper.assertValueEqual(count(session, player, lining), 4, "linings after closing");
            helper.assertValueEqual(count(session, player, Items.STICK), 36 * 64, "sticks after closing");
        }
        helper.succeed();
    }

    /** Every way to take something out of a slot, with armour in a stack. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void stackedArmourIsLinedOneByOne(GameTestHelper helper) {
        Item armour = TestGear.STACKABLE.get();
        Item lining = Linings.COOL.get();
        for (ClickType type : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW)) {
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = session.join();
                SmithingMenu menu = open(session, player);
                menu.getSlot(ARMOUR).set(new ItemStack(armour, 5));
                menu.getSlot(LINING).set(new ItemStack(lining, 3));
                helper.assertValueEqual(result(player).getCount(), 1, "offered");
                int lined = 0;
                for (int i = 0; i < 6; i++) {
                    click(player, RESULT, type);
                    int left = menu.getSlot(LINING).getItem().getCount();
                    lined = 0;
                    for (ItemStack stack : everything(session, player)) {
                        lined += stack.is(armour) && stack.has(Linings.COMPONENT) ? stack.getCount() : 0;
                    }
                    helper.assertValueEqual(lined, 3 - left, "lined after " + type + " number " + i);
                    helper.assertValueEqual(count(session, player, armour), 5, "helmets after " + type);
                    helper.assertValueEqual(count(session, player, lining), left, "linings after " + type);
                }
                // A swap only works into an empty slot, everything else until the linings are used up.
                helper.assertValueEqual(lined, type == ClickType.SWAP ? 1 : 3, "lined in the end by " + type);
            }
        }
        helper.succeed();
    }

    private static List<ItemStack> everything(PlayerSession session, ServerPlayer player) {
        List<ItemStack> all = new ArrayList<>(player.getInventory().items);
        all.add(player.containerMenu.getCarried());
        session.level
                .getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(20))
                .forEach(entity -> all.add(entity.getItem()));
        return all;
    }

    /** Both at the same block. Each has slots of their own. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void twoPlayersAtOneTable(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer first = session.join();
            ServerPlayer second = session.join();
            SmithingMenu menu = open(session, first);
            open(session, second);
            menu.getSlot(ARMOUR).set(new ItemStack(Items.IRON_HELMET));
            menu.getSlot(LINING).set(new ItemStack(Linings.WARM.get()));
            helper.assertTrue(result(second).isEmpty(), "offered to somebody else");
            click(second, RESULT, ClickType.QUICK_MOVE);
            helper.assertValueEqual(second.getInventory().countItem(Items.IRON_HELMET), 0, "taken by somebody else");
            second.containerMenu.getSlot(ARMOUR).set(new ItemStack(Items.GOLDEN_HELMET));
            second.containerMenu.getSlot(LINING).set(new ItemStack(Linings.COOL.get()));
            click(first, RESULT, ClickType.QUICK_MOVE);
            click(second, RESULT, ClickType.QUICK_MOVE);
            click(first, RESULT, ClickType.QUICK_MOVE);
            helper.assertValueEqual(first.getInventory().countItem(Items.IRON_HELMET), 1, "helmets of the first");
            helper.assertValueEqual(second.getInventory().countItem(Items.GOLDEN_HELMET), 1, "helmets of the second");
            for (ServerPlayer player : List.of(first, second)) {
                for (int slot = 0; slot <= RESULT; slot++) {
                    helper.assertTrue(player.containerMenu.getSlot(slot).getItem().isEmpty(), "all is used up");
                }
            }
            // The offer goes away together with what it needs.
            menu.getSlot(ARMOUR).set(new ItemStack(Items.IRON_HELMET));
            menu.getSlot(LINING).set(new ItemStack(Linings.WARM.get()));
            click(first, LINING, ClickType.QUICK_MOVE);
            click(first, RESULT, ClickType.PICKUP);
            helper.assertTrue(menu.getCarried().isEmpty(), "without a lining");
        }
        helper.succeed();
    }

    /** Off: no protection, and no lining is used up. The armour keeps its lining, which works again when they are on. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void liningsCanBeSwitchedOff(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            ItemStack plain = new ItemStack(Items.IRON_CHESTPLATE);
            ItemStack lined = TestGear.lined(plain, Linings.WARM.get());
            ItemStack leather = TestGear.lined(new ItemStack(Items.LEATHER_CHESTPLATE), Linings.WARM.get());
            SmithingMenu menu = open(session, player);
            for (boolean on : new boolean[] {true, false, true}) {
                session.override(HitzeConfig.LININGS, on);
                String when = on ? " while on" : " while off";
                session.wear(player, lined);
                helper.assertValueEqual(
                        Surroundings.comfortRange(player), on ? new ComfortRange(-3, 31) : new ComfortRange(0, 32), "comfort" + when);
                session.wear(player, leather);
                helper.assertValueEqual(
                        Surroundings.comfortRange(player), on ? new ComfortRange(-4, 31) : new ComfortRange(-1, 32), "leather" + when);
                session.wear(player);
                helper.assertTrue(lined.has(Linings.COMPONENT), "the lining stays in the armour");
                helper.assertValueEqual(ProtectionTexts.lines(lined, true).size(), on ? 3 : 1, "lines of the tooltip" + when);

                menu.getSlot(ARMOUR).set(plain.copy());
                menu.getSlot(LINING).set(new ItemStack(Linings.WARM.get()));
                helper.assertValueEqual(result(player).isEmpty(), !on, "no new lining" + when);
                menu.getSlot(ARMOUR).set(ItemStack.EMPTY);
                menu.getSlot(LINING).set(ItemStack.EMPTY);
            }
        }
        helper.succeed();
    }

    /** Upgrades and trims are as before, and a lining survives both. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void recipesOfTheGameStay(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            SmithingMenu menu = open(session, player);
            ItemStack plain = rich(session, Items.DIAMOND_CHESTPLATE);
            for (ItemStack armour : List.of(plain, TestGear.lined(plain, Linings.WARM.get()))) {
                menu.getSlot(TEMPLATE_SLOT).set(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 2));
                menu.getSlot(ARMOUR).set(armour.copy());
                menu.getSlot(LINING).set(new ItemStack(Items.NETHERITE_INGOT, 2));
                assertSame(helper, result(player), armour.transmuteCopy(Items.NETHERITE_CHESTPLATE), "upgrade");
                click(player, RESULT, ClickType.PICKUP);
                helper.assertValueEqual(menu.getSlot(TEMPLATE_SLOT).getItem().getCount(), 1, "templates left");
                helper.assertValueEqual(menu.getSlot(LINING).getItem().getCount(), 1, "ingots left");
                menu.setCarried(ItemStack.EMPTY);

                menu.getSlot(TEMPLATE_SLOT).set(new ItemStack(Items.WILD_ARMOR_TRIM_SMITHING_TEMPLATE));
                menu.getSlot(ARMOUR).set(armour.copy());
                menu.getSlot(LINING).set(new ItemStack(Items.REDSTONE));
                var registries = session.level.registryAccess();
                ItemStack trimmed = armour.copy();
                trimmed.set(
                        DataComponents.TRIM,
                        new ArmorTrim(
                                registries
                                        .registryOrThrow(Registries.TRIM_MATERIAL)
                                        .getHolderOrThrow(TrimMaterials.REDSTONE),
                                registries
                                        .registryOrThrow(Registries.TRIM_PATTERN)
                                        .getHolderOrThrow(TrimPatterns.WILD)));
                assertSame(helper, result(player), trimmed, "trim");
                menu.getSlot(TEMPLATE_SLOT).set(ItemStack.EMPTY);
                helper.assertTrue(result(player).isEmpty(), "a trim without a template");
            }
        }
        helper.succeed();
    }

    /** A lining that would do nothing must not be used up. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void noLiningsWhileTheyDoNothing(GameTestHelper helper) {
        List<Consumer<PlayerSession>> reasons = List.of(
                session -> session.override(HitzeConfig.MODE, HitzeConfig.Mode.OFF), PlayerSession::switchRaureifOff);
        for (Consumer<PlayerSession> reason : reasons) {
            try (PlayerSession session = new PlayerSession(helper)) {
                ServerPlayer player = session.join();
                SmithingMenu menu = open(session, player);
                reason.accept(session);
                menu.getSlot(ARMOUR).set(new ItemStack(Items.IRON_BOOTS));
                menu.getSlot(LINING).set(new ItemStack(Linings.WARM.get()));
                helper.assertTrue(result(player).isEmpty(), "offered while it does nothing");
                click(player, RESULT, ClickType.QUICK_MOVE);
                helper.assertValueEqual(count(session, player, Linings.WARM.get()), 1, "linings");
                menu.getSlot(TEMPLATE_SLOT).set(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
                menu.getSlot(ARMOUR).set(TestGear.lined(new ItemStack(Items.DIAMOND_BOOTS), Linings.WARM.get()));
                menu.getSlot(LINING).set(new ItemStack(Items.NETHERITE_INGOT));
                assertSame(
                        helper,
                        result(player),
                        TestGear.lined(new ItemStack(Items.NETHERITE_BOOTS), Linings.WARM.get()),
                        "an upgrade keeps the lining");
            }
        }
        helper.succeed();
    }

    /** Machines of other mods can use a recipe without asking first. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingComesFromNothing(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        ItemStack armour = new ItemStack(Items.IRON_BOOTS);
        ItemStack lining = new ItemStack(Linings.WARM.get());
        for (var holder : helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.SMITHING)) {
            if (holder.value() instanceof LiningRecipe recipe) {
                for (var input : List.of(
                        new SmithingRecipeInput(ItemStack.EMPTY, ItemStack.EMPTY, lining),
                        new SmithingRecipeInput(ItemStack.EMPTY, armour, ItemStack.EMPTY))) {
                    helper.assertTrue(recipe.assemble(input, registries).isEmpty(), "result without an input");
                }
            }
        }
        helper.assertTrue(ItemStack.EMPTY.getComponentsPatch().isEmpty(), "the empty stack is still empty");
        helper.succeed();
    }

    /** What recipe viewers and clients see. JEI, EMI and REI only know the class of the game. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void recipesCanBeShownAndSent(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        Set<String> found = new TreeSet<>();
        for (var holder : helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.SMITHING)) {
            if (!(holder.value() instanceof LiningRecipe recipe)) {
                continue;
            }
            found.add(holder.id().toString());
            helper.assertTrue((Object) recipe instanceof SmithingTransformRecipe, "known to recipe viewers");
            helper.assertFalse(recipe.isIncomplete(), "complete without a template");
            helper.assertTrue(recipe.getResultItem(registries).has(Linings.COMPONENT), "the example has a lining");
            RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
            Recipe.STREAM_CODEC.encode(buffer, recipe);
            Recipe<?> received = Recipe.STREAM_CODEC.decode(buffer);
            helper.assertValueEqual(buffer.readableBytes(), 0, "bytes left");
            var ops = registries.createSerializationContext(JsonOps.INSTANCE);
            Recipe<?> read = Recipe.CODEC
                    .encodeStart(ops, recipe)
                    .flatMap(json -> Recipe.CODEC.parse(ops, json))
                    .getOrThrow();
            ItemStack lining = new ItemStack(recipe.getResultItem(registries).get(Linings.COMPONENT) == null
                    ? Items.AIR
                    : BuiltInRegistries.ITEM.get(recipe.getResultItem(registries).get(Linings.COMPONENT)));
            var input = new SmithingRecipeInput(ItemStack.EMPTY, new ItemStack(Items.TURTLE_HELMET), lining);
            for (Recipe<?> copy : List.of(received, read)) {
                helper.assertTrue(
                        copy instanceof LiningRecipe other && other.matches(input, helper.getLevel()), "copy works");
            }
        }
        helper.assertValueEqual(
                found,
                Set.of(
                        "raureif_hitze:cool_lining_smithing",
                        "raureif_hitze:warm_lining_smithing",
                        "yourpack:membrane_lining"),
                "recipes for linings");
        helper.succeed();
    }

    /** From what players find early, and shown in the recipe book as soon as they have some of it. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void liningsAreCrafted(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            Map<Item, List<Item>> recipes = new LinkedHashMap<>();
            recipes.put(Items.RABBIT_HIDE, List.of(Items.WHITE_WOOL, Items.RED_WOOL));
            recipes.put(Items.LEATHER, List.of(Items.BLACK_WOOL, Items.BLACK_WOOL));
            recipes.put(Items.PAPER, List.of(Items.STRING, Items.STRING));
            recipes.forEach((middle, sides) -> {
                Item expected = middle == Items.PAPER ? Linings.COOL.get() : Linings.WARM.get();
                CraftingInput input = CraftingInput.of(
                        3,
                        1,
                        List.of(new ItemStack(sides.get(0)), new ItemStack(middle), new ItemStack(sides.get(1))));
                var recipe = session.level
                        .getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, input, session.level)
                        .orElseThrow();
                assertSame(
                        helper,
                        recipe.value().assemble(input, session.level.registryAccess()),
                        new ItemStack(expected),
                        "from " + middle);
                ServerPlayer player = session.join();
                helper.assertFalse(player.getRecipeBook().contains(recipe), "known before");
                player.getInventory().add(new ItemStack(middle));
                player.inventoryMenu.broadcastChanges();
                helper.assertTrue(player.getRecipeBook().contains(recipe), "known with " + middle);
            });
        }
        helper.succeed();
    }

    /** ARM-5 for linings: a datapack alone adds one, with the files of the wiki. */
    @GameTest(template = TEMPLATE, batch = BATCH, skyAccess = true)
    public static void datapackAddsALining(GameTestHelper helper) {
        try (PlayerSession session = new PlayerSession(helper)) {
            ServerPlayer player = session.join();
            SmithingMenu menu = open(session, player);
            menu.getSlot(ARMOUR).set(new ItemStack(Items.IRON_CHESTPLATE));
            menu.getSlot(LINING).set(new ItemStack(Items.PHANTOM_MEMBRANE));
            click(player, RESULT, ClickType.PICKUP);
            ItemStack lined = menu.getCarried();
            menu.setCarried(ItemStack.EMPTY);
            assertSame(
                    helper,
                    lined,
                    TestGear.lined(new ItemStack(Items.IRON_CHESTPLATE), Items.PHANTOM_MEMBRANE),
                    "result");
            session.wear(player, ItemStack.EMPTY, lined);
            helper.assertValueEqual(
                    ExposureApi.get().comfortRange(player), new ComfortRange(-2, 34), "with the new lining");
            helper.assertValueEqual(
                    ProtectionTexts.lines(lined, true).stream().map(Component::getString).toList(),
                    List.of(
                            Items.PHANTOM_MEMBRANE.getDescription().getString(),
                            Component.translatable("protection.raureif_hitze.cold", "+2").getString(),
                            Component.translatable("protection.raureif_hitze.heat", "+2").getString()),
                    "tooltip");
        }
        helper.succeed();
    }
}
