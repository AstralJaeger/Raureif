package io.github.astraljaeger.raureif.glut.platform;

import io.github.astraljaeger.raureif.glut.domain.Fuel;
import io.github.astraljaeger.raureif.kern.api.menu.DeviceMenu;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/** The menu, with real players who send their clicks to the server. */
@GameTestHolder(GlutMod.ID)
@PrefixGameTestTemplate(false)
public final class MenuGameTests {
    private static final String TEMPLATE = "empty";
    private static final String BATCH = "menu";

    /** Slots of the menu: that of the device, the first one of the inventory, and the first one of the hotbar. */
    private static final int FUEL = 0;

    private static final int BAG = 1;
    private static final int HOTBAR = 28;
    private static final int OUTSIDE = AbstractContainerMenu.SLOT_CLICKED_OUTSIDE;

    private MenuGameTests() {}

    /** A heater, and players who stand beside it. On close, all of them are gone. */
    private static final class Visit implements AutoCloseable {
        final GameTestHelper helper;
        final DeviceSession session;
        final BlockPos pos;
        final DeviceBlockEntity device;
        private final Deque<ServerPlayer> players = new ArrayDeque<>();

        Visit(GameTestHelper helper) {
            this.helper = helper;
            session = new DeviceSession(helper);
            pos = session.pos;
            session.place(GlutMod.HEATER_ITEM.get(), pos, Direction.NORTH);
            device = session.device(pos);
        }

        ServerPlayer player() {
            ServerPlayer player = helper.makeMockServerPlayerInLevel();
            players.push(player);
            player.setGameMode(GameType.SURVIVAL);
            player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5);
            player.getInventory().clearContent();
            return player;
        }

        /** With an empty hand, and at the chimney, so that both blocks are tried. */
        void open(ServerPlayer player) {
            BlockPos chimney = pos.above();
            session.state(chimney).useWithoutItem(session.level, player, new BlockHitResult(chimney.getCenter(), Direction.UP, chimney, false));
            helper.assertTrue(player.containerMenu instanceof FuelMenu, "a click opens the menu");
        }

        static void click(ServerPlayer player, int slot, int button, ClickType type) {
            AbstractContainerMenu menu = player.containerMenu;
            player.connection.handleContainerClick(new ServerboundContainerClickPacket(
                    menu.containerId, menu.getStateId(), slot, button, type, ItemStack.EMPTY, Int2ObjectMaps.emptyMap()));
        }

        static void press(ServerPlayer player, int button) {
            player.connection.handleContainerButtonClick(new ServerboundContainerButtonClickPacket(player.containerMenu.containerId, button));
        }

        ItemStack inside() {
            return device.fuel.getStackInSlot(0);
        }

        void assertInside(Item item, int count, String when) {
            helper.assertTrue(inside().is(item) && inside().getCount() == count, when + ": " + inside());
        }

        /** The server saves a player on removal, so the files are deleted afterwards. */
        @Override
        public void close() {
            MinecraftServer server = session.level.getServer();
            for (ServerPlayer player : players) {
                player.containerMenu.setCarried(ItemStack.EMPTY);
                player.getInventory().clearContent();
                server.getPlayerList().remove(player);
                String id = player.getStringUUID();
                try {
                    for (Path file : List.of(
                            server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"),
                            server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"),
                            server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"),
                            server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"))) {
                        Files.deleteIfExists(file);
                    }
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }
            session.close();
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fuelGoesInAndOutWithClicks(GameTestHelper helper) {
        try (Visit visit = new Visit(helper)) {
            ServerPlayer player = visit.player();
            Inventory bag = player.getInventory();
            bag.setItem(9, new ItemStack(Items.COAL, 40));
            bag.setItem(10, new ItemStack(Items.COAL, 40));
            bag.setItem(11, new ItemStack(Items.DIRT, 5));
            bag.setItem(0, new ItemStack(Items.OAK_PLANKS, 7));
            visit.open(player);
            Visit.click(player, BAG, 0, ClickType.QUICK_MOVE);
            visit.assertInside(Items.COAL, 40, "Shift and a click");
            var chunk = visit.session.level.getChunkAt(visit.pos);
            chunk.setUnsaved(false);
            Visit.click(player, BAG + 1, 0, ClickType.QUICK_MOVE);
            visit.assertInside(Items.COAL, 64, "no more than a stack");
            helper.assertTrue(chunk.isUnsaved(), "the world must save it");
            helper.assertValueEqual(bag.getItem(10).getCount(), 16, "the rest");
            Visit.click(player, BAG + 2, 0, ClickType.QUICK_MOVE);
            helper.assertValueEqual(bag.getItem(1).getCount() + bag.getItem(8).getCount(), 5, "dirt goes to the hotbar");
            Visit.click(player, HOTBAR, 0, ClickType.QUICK_MOVE);
            helper.assertValueEqual(bag.getItem(0).getCount(), 7, "other fuel has no room");

            Visit.click(player, HOTBAR, 0, ClickType.PICKUP);
            Visit.click(player, FUEL, 0, ClickType.PICKUP);
            visit.assertInside(Items.OAK_PLANKS, 7, "other fuel in the hand takes its place");
            helper.assertValueEqual(player.containerMenu.getCarried().getCount(), 64, "coal in the hand");
            Visit.click(player, BAG + 20, 0, ClickType.PICKUP);
            Visit.click(player, FUEL, 1, ClickType.PICKUP);
            helper.assertValueEqual(player.containerMenu.getCarried().getCount(), 4, "half of the planks");
            Visit.click(player, BAG + 21, 0, ClickType.PICKUP);
            Visit.click(player, FUEL, 0, ClickType.QUICK_MOVE);
            helper.assertTrue(visit.inside().isEmpty(), "Shift and a click takes all out");

            bag.setItem(12, new ItemStack(Items.DIRT));
            Visit.click(player, BAG + 3, 0, ClickType.PICKUP);
            Visit.click(player, FUEL, 0, ClickType.PICKUP);
            helper.assertTrue(visit.inside().isEmpty(), "dirt does not burn");
            Visit.click(player, BAG + 3, 0, ClickType.PICKUP);

            visit.device.fuel.setStackInSlot(0, new ItemStack(Items.BUCKET));
            Visit.click(player, FUEL, 0, ClickType.QUICK_MOVE);
            helper.assertTrue(bag.contains(new ItemStack(Items.BUCKET)) && visit.inside().isEmpty(), "the empty bucket of lava");
        }
        helper.succeed();
    }

    /** Seen on both blocks. The ends of the scale are ends, and a button that is not there does nothing. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theButtonsWork(GameTestHelper helper) {
        try (Visit visit = new Visit(helper)) {
            ServerPlayer player = visit.player();
            visit.open(player);
            int[] buttons = {DeviceMenu.HIGHER, DeviceMenu.HIGHER, DeviceMenu.LOWER, DeviceMenu.LOWER, DeviceMenu.LOWER, DeviceMenu.LOWER, 17};
            float[] targets = {15, 15, 10, 5, 0, 0, 0};
            int[] steps = {4, 4, 3, 2, 1, 1, 1};
            for (int i = 0; i < buttons.length; i++) {
                Visit.press(player, buttons[i]);
                helper.assertValueEqual(visit.device.device().thermostat().target(), targets[i], "after clicks: " + (i + 1));
                for (BlockPos each : new BlockPos[] {visit.pos, visit.pos.above()}) {
                    helper.assertValueEqual(
                            visit.session.state(each).getValue(DeviceBlock.THERMOSTAT), steps[i], "look after clicks: " + (i + 1));
                }
            }
            player.setGameMode(GameType.ADVENTURE);
            Visit.press(player, DeviceMenu.HIGHER);
            helper.assertValueEqual(visit.device.device().thermostat().target(), 0f, "in Adventure mode");
            player.setGameMode(GameType.SURVIVAL);
            Visit.press(player, DeviceMenu.SHOW_ROOM); // must not fail before the room is known
            player.moveTo(visit.pos.getX() + 30, visit.pos.getY(), visit.pos.getZ());
            Visit.press(player, DeviceMenu.HIGHER);
            helper.assertValueEqual(visit.device.device().thermostat().target(), 0f, "from far away");

            player.moveTo(visit.pos.getX() + 0.5, visit.pos.getY(), visit.pos.getZ() + 2.5);
            player.closeContainer();
            player.setShiftKeyDown(true);
            visit.session.state(visit.pos).useWithoutItem(
                    visit.session.level, player, new BlockHitResult(visit.pos.getCenter(), Direction.UP, visit.pos, false));
            helper.assertFalse(player.containerMenu instanceof FuelMenu, "while sneaking, it only shows its room");
        }
        helper.succeed();
    }

    /** What is in the hand goes in, as into a campfire. If there is no room, the menu opens, so that one can make room. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aClickWithFuelPutsItIn(GameTestHelper helper) {
        try (Visit visit = new Visit(helper)) {
            ServerPlayer player = visit.player();
            var hit = new BlockHitResult(visit.pos.getCenter(), Direction.UP, visit.pos, false);
            for (boolean fits : new boolean[] {true, false}) {
                ItemStack coal = new ItemStack(Items.COAL, 64);
                player.setItemInHand(InteractionHand.MAIN_HAND, coal);
                player.gameMode.useItemOn(player, visit.session.level, coal, InteractionHand.MAIN_HAND, hit);
                visit.assertInside(Items.COAL, 64, "a full stack");
                helper.assertValueEqual(player.getMainHandItem().getCount(), fits ? 0 : 64, "in the hand");
                helper.assertValueEqual(player.containerMenu instanceof FuelMenu, !fits, "the menu is open");
            }
        }
        helper.succeed();
    }

    /** The game closes the menu a moment later. Whoever clicks before that gets nothing. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nobodyTakesFuelFromFarAwayOrFromABrokenHeater(GameTestHelper helper) {
        for (boolean isBroken : new boolean[] {false, true}) {
            try (Visit visit = new Visit(helper)) {
                ServerPlayer player = visit.player();
                visit.device.fuel.setStackInSlot(0, new ItemStack(Items.COAL, 20));
                visit.open(player);
                if (isBroken) {
                    visit.session.level.destroyBlock(visit.pos, false);
                } else {
                    player.moveTo(visit.pos.getX() + 30, visit.pos.getY(), visit.pos.getZ());
                }
                for (ClickType type : new ClickType[] {ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW}) {
                    Visit.click(player, FUEL, 0, type);
                }
                helper.assertFalse(player.containerMenu.stillValid(player), "the menu must close");
                helper.assertFalse(player.getInventory().contains(new ItemStack(Items.COAL)), "nothing in the inventory");
                helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "nothing in the hand");
                helper.assertValueEqual(visit.session.drops(Items.COAL), isBroken ? 20 : 0, "on the ground");
                helper.assertValueEqual(visit.inside().getCount(), isBroken ? 0 : 20, "in the device");
            }
        }
        helper.succeed();
    }

    /**
     * Two players click on everything, in every way that the game knows, while pipes put fuel in and take out what they can. Then
     * somebody breaks the heater, and they go on clicking.
     */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void nothingIsLostOrDoubled(GameTestHelper helper) {
        for (int seed = 0; seed < 12; seed++) {
            RandomSource random = RandomSource.create(seed);
            try (Visit visit = new Visit(helper)) {
                ServerPlayer[] players = {visit.player(), visit.player()};
                for (ServerPlayer player : players) {
                    Inventory bag = player.getInventory();
                    bag.setItem(0, new ItemStack(Items.COAL, 64));
                    bag.setItem(9, new ItemStack(Items.COAL, 30));
                    bag.setItem(10, new ItemStack(Items.LAVA_BUCKET));
                    bag.setItem(11, new ItemStack(Items.DIRT, 20));
                    bag.setItem(12, new ItemStack(Items.BUCKET, 3));
                    bag.setItem(13, new ItemStack(Items.OAK_PLANKS, 50));
                    visit.open(player);
                }
                IItemHandler pipe = visit.session.level.getCapability(Capabilities.ItemHandler.BLOCK, visit.pos, Direction.DOWN);
                Map<Item, Integer> outside = new TreeMap<>((a, b) -> Integer.compare(Item.getId(a), Item.getId(b)));
                Map<Item, Integer> before = count(visit, players, outside);
                for (int step = 0; step < 600; step++) {
                    if (random.nextInt(8) == 0) {
                        ItemStack stack = new ItemStack(random.nextBoolean() ? Items.COAL : Items.LAVA_BUCKET);
                        outside.merge(stack.getItem(), pipe.insertItem(0, stack.copy(), false).getCount() - 1, Integer::sum);
                    } else if (random.nextInt(8) == 0) {
                        ItemStack taken = pipe.extractItem(0, 64, false);
                        outside.merge(taken.getItem(), taken.getCount(), Integer::sum);
                    } else {
                        clickSomewhere(players[random.nextInt(2)], random);
                    }
                    helper.assertValueEqual(count(visit, players, outside), before, "items, seed " + seed + ", step " + step);
                }
                visit.session.level.destroyBlock(visit.pos, false);
                for (int step = 0; step < 50; step++) {
                    clickSomewhere(players[random.nextInt(2)], random);
                }
                helper.assertValueEqual(count(visit, players, outside), before, "items after it was broken, seed " + seed);
            }
        }
        helper.succeed();
    }

    private static void clickSomewhere(ServerPlayer player, RandomSource random) {
        ClickType[] types = {
            ClickType.PICKUP, ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW, ClickType.PICKUP_ALL,
            ClickType.QUICK_CRAFT
        };
        ClickType type = types[random.nextInt(types.length)];
        int slot = switch (random.nextInt(4)) {
            case 0, 1 -> FUEL;
            case 2 -> BAG + random.nextInt(36);
            default -> HOTBAR + random.nextInt(3);
        };
        if (type == ClickType.QUICK_CRAFT) {
            // Start, over two slots, and the end
            Visit.click(player, OUTSIDE, 0, type);
            Visit.click(player, FUEL, 1, type);
            Visit.click(player, slot, 1, type);
            Visit.click(player, OUTSIDE, 2, type);
            return;
        }
        int button = type == ClickType.SWAP ? random.nextInt(3) : random.nextInt(2);
        Visit.click(player, type == ClickType.PICKUP && random.nextInt(20) == 0 ? OUTSIDE : slot, button, type);
    }

    private static Map<Item, Integer> count(Visit visit, ServerPlayer[] players, Map<Item, Integer> outside) {
        Map<Item, Integer> all = new TreeMap<>((a, b) -> Integer.compare(Item.getId(a), Item.getId(b)));
        all.putAll(outside);
        add(all, visit.inside());
        for (ServerPlayer player : players) {
            add(all, player.containerMenu.getCarried());
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                add(all, player.getInventory().getItem(i));
            }
        }
        visit.session.level
                .getEntitiesOfClass(ItemEntity.class, new AABB(visit.pos).inflate(20))
                .forEach(entity -> add(all, entity.getItem()));
        all.values().removeIf(count -> count == 0);
        return all;
    }

    private static void add(Map<Item, Integer> all, ItemStack stack) {
        if (!stack.isEmpty()) {
            all.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theFlameBurnsDown(GameTestHelper helper) {
        try (Visit visit = new Visit(helper)) {
            DeviceBlockEntity device = visit.device;
            Reading reading = new Reading(device);
            helper.assertValueEqual(reading.flame(), 0f, "nothing burns");
            device.fuel.setStackInSlot(0, new ItemStack(Items.COAL, 2));
            helper.assertValueEqual(reading.flame(), 0f, "it is not lit yet");
            setState(visit, device, "running");
            helper.assertValueEqual(reading.flame(), 1f, "just lit");
            int coal = Fuel.ticks(1_600);
            device.use(coal / 4);
            helper.assertValueEqual(reading.flame(), 0.75f, "three quarters are left");
            CompoundTag saved = device.saveWithFullMetadata(visit.session.level.registryAccess());
            DeviceBlockEntity loaded = DeviceBlockEntity.heater(visit.pos, visit.session.state(visit.pos));
            loaded.loadWithComponents(saved, visit.session.level.registryAccess());
            loaded.setLevel(visit.session.level);
            helper.assertValueEqual(new Reading(loaded).flame(), 0.75f, "after loading");
            helper.assertValueEqual(loaded.fuel.getStackInSlot(0).getCount(), 1, "fuel after loading");
            saved.remove("whole");
            loaded.loadWithComponents(saved, visit.session.level.registryAccess());
            helper.assertValueEqual(new Reading(loaded).flame(), 1f, "from a world before there was a flame");
            device.use(3 * coal / 4 - 1);
            helper.assertTrue(reading.flame() > 0, "the last tick still burns");
            for (String state : new String[] {"off", "idle", "empty", "disabled"}) {
                setState(visit, device, state);
                helper.assertValueEqual(reading.flame(), 0f, "as in a furnace, only what burns has a flame: " + state);
            }
            device.fuel.setStackInSlot(0, new ItemStack(Items.LAVA_BUCKET));
            device.use(2);
            for (Reading.Value value : Reading.Value.values()) {
                int number = device.get(value.ordinal());
                helper.assertTrue(number == (short) number, value + " must fit into 16 bits: " + number);
            }
        }
        helper.succeed();
    }

    private static void setState(Visit visit, DeviceBlockEntity device, String state) {
        CompoundTag saved = device.saveWithFullMetadata(visit.session.level.registryAccess());
        saved.putString("state", state);
        device.loadWithComponents(saved, visit.session.level.registryAccess());
    }
}
