package io.github.astraljaeger.raureif.dunst.platform;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * A machine of a real mod, only by its names in the registries and by what NeoForge offers, because Raureif never compiles
 * against other mods. For the runs of the project {@code packtest}.
 */
final class RealMachine {
    private static final GameProfile WORKER = new GameProfile(UUID.fromString("7a1f1c52-6a53-4a5b-9d1b-0d8a1b9d6c11"), "packtest-worker");

    final GameTestHelper helper;
    final ServerLevel level;
    final BlockPos pos;

    RealMachine(GameTestHelper helper, BlockPos pos) {
        this.helper = helper;
        this.level = helper.getLevel();
        this.pos = pos;
    }

    /**
     * Until machines tick in the chunk of a test and in those around it, where a large machine can reach into. The framework only
     * waits for the first one, and not for its entities, without which no machine ticks. From then on, a test can count ticks.
     */
    static void waitUntilMachinesTick(GameTestHelper helper) {
        TestChunks.loadAround(helper, 1);
    }

    /** High above the test, so that nothing else is close. It ticks from the next tick on. */
    static RealMachine place(GameTestHelper helper, String block, String... states) {
        return place(helper, 0, block, states);
    }

    /** @param up blocks further up, for several machines */
    static RealMachine place(GameTestHelper helper, int up, String block, String... states) {
        waitUntilMachinesTick(helper);
        RealMachine machine = new RealMachine(helper, helper.absolutePos(BlockPos.ZERO).above(20 + up));
        machine.level.setBlockAndUpdate(machine.pos, state(block, states));
        return machine;
    }

    /** @param states such as {@code lit=true} */
    static BlockState state(String id, String... states) {
        Block block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
        BlockState state = block.defaultBlockState();
        for (String part : states) {
            state = with(state, block.getStateDefinition().getProperty(part.split("=")[0]), part.split("=")[1]);
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    static ItemStack item(String id, int count) {
        Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
        return new ItemStack(item, count);
    }

    BlockState state() {
        return level.getBlockState(pos);
    }

    String shown(String property) {
        BlockState state = state();
        Property<?> found = state.getBlock().getStateDefinition().getProperty(property);
        return found == null ? "no " + property : name(state, found);
    }

    private static <T extends Comparable<T>> String name(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    CompoundTag saved() {
        return level.getBlockEntity(pos).saveCustomOnly(level.registryAccess());
    }

    // What it gets

    private static List<Direction> sides() {
        List<Direction> sides = new ArrayList<>(List.of(Direction.values()));
        sides.add(null);
        return sides;
    }

    /** Through any side that takes it. */
    void insert(String id, int count) {
        ItemStack left = item(id, count);
        for (Direction side : sides()) {
            IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
            for (int slot = 0; items != null && slot < items.getSlots() && !left.isEmpty(); slot++) {
                left = items.insertItem(slot, left, false);
            }
        }
        helper.assertTrue(left.isEmpty(), state() + " does not take " + id);
    }

    /** As if it had saved this, for what only a player can put into it by its screen. */
    void load(String data) {
        try {
            CompoundTag all = saved().merge(TagParser.parseTag(data));
            level.getBlockEntity(pos).loadCustomOnly(all, level.registryAccess());
            level.getBlockEntity(pos).setChanged();
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(data, e);
        }
    }

    void put(int slot, ItemStack stack) {
        ((Container) level.getBlockEntity(pos)).setItem(slot, stack);
    }

    void charge(int energy) {
        int left = energy;
        for (Direction side : sides()) {
            IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
            for (int i = 0; storage != null && left > 0 && i < 1_000; i++) {
                int taken = storage.receiveEnergy(left, false);
                left -= taken;
                if (taken == 0) {
                    break;
                }
            }
        }
        helper.assertTrue(left < energy, state() + " takes no energy");
    }

    boolean fill(BlockPos part, String fluid, int amount) {
        FluidStack stack =
                new FluidStack(BuiltInRegistries.FLUID.getOptional(ResourceLocation.parse(fluid)).orElseThrow(), amount);
        for (Direction side : sides()) {
            IFluidHandler tank = level.getCapability(Capabilities.FluidHandler.BLOCK, part, side);
            if (tank != null && tank.fill(stack, IFluidHandler.FluidAction.EXECUTE) > 0) {
                return true;
            }
        }
        return false;
    }

    /** As a player with this item in the hand. */
    void use(String id) {
        FakePlayer player = FakePlayerFactory.get(level, WORKER);
        ItemStack stack = item(id, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(
                player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    // What Raureif makes of it

    /** Asks again, also within the same minute. */
    float smoke() {
        Burning.forgetFailures();
        return Burning.sources(level.getChunkAt(pos)).stream()
                .filter(source -> source.pos().equals(pos))
                .map(Burning.Source::smoke)
                .findFirst()
                .orElse(0f);
    }

    boolean isHot() {
        return ClimateApi.get().hasHeatSourceNearby(level, pos, 0);
    }

    void check(double smoke, boolean hot, String when) {
        String what = BuiltInRegistries.BLOCK.getKey(state().getBlock()) + " " + when + ", " + state();
        helper.assertTrue(Math.abs(smoke() - smoke) < 0.001, "smoke of " + what + ": " + smoke() + ", not " + smoke);
        helper.assertValueEqual(isHot(), hot, "heat of " + what);
    }
}
