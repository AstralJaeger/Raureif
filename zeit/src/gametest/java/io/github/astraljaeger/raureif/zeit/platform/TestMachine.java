package io.github.astraljaeger.raureif.zeit.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.zeit.api.AgingApi;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** What other mods bring: a machine with a block entity, acid rain, and a protection. Only in tests, where all are off at first. */
@Mod(ZeitMod.ID)
public final class TestMachine {
    static final ResourceLocation ACID_RAIN = id("gametest_acid_rain");

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, ZeitMod.ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ZeitMod.ID);

    static final DeferredHolder<Block, Block> MACHINE = BLOCKS.register("gametest_machine", Machine::new);

    /** The same, but it is in the tag for machines that do not matter. */
    static final DeferredHolder<Block, Block> HARMLESS = BLOCKS.register("gametest_harmless_machine", Machine::new);

    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Entity>> ENTITY = ENTITIES.register(
            "gametest_machine", () -> BlockEntityType.Builder.of(Entity::new, MACHINE.get(), HARMLESS.get()).build(null));

    static boolean isAcid;
    static boolean isProtected;

    public TestMachine(IEventBus modBus) {
        BLOCKS.register(modBus);
        ENTITIES.register(modBus);
        ClimateApi.get().registerPlaceCondition(ACID_RAIN, (level, pos) -> isAcid);
        AgingApi.get().registerProtection(id("gametest"), (level, pos, state) -> isProtected);
    }

    static void reset() {
        isAcid = false;
        isProtected = false;
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(ZeitMod.ID, name);
    }

    private static final class Machine extends Block implements EntityBlock {
        Machine() {
            super(BlockBehaviour.Properties.of());
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Entity(pos, state);
        }
    }

    private static final class Entity extends BlockEntity {
        Entity(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }
    }
}
