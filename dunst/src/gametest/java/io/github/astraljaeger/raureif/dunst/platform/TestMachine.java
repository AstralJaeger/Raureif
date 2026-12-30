package io.github.astraljaeger.raureif.dunst.platform;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

/** A machine of another mod: it saves whatever a test wants, and shows the state {@code active}, which can mean anything. */
@Mod(DunstMod.ID)
public final class TestMachine {
    /** Not Dunst, which has no blocks. */
    static final String MOD = "gametest_machines";

    static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MOD);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD);

    static final DeferredHolder<Block, Block> BLOCK = BLOCKS.register("machine", Machine::new);

    private static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Entity>> ENTITY = ENTITIES.register(
            "machine", () -> BlockEntityType.Builder.of(Entity::new, BLOCK.get()).build(null));

    public TestMachine(IEventBus modBus) {
        BLOCKS.register(modBus);
        ENTITIES.register(modBus);
        // A heater too, for furnaces beside it.
        modBus.addListener((AddPackFindersEvent event) -> event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "gametest_pack"),
                PackType.SERVER_DATA,
                Component.literal("Raureif: Dunst, tests"),
                PackSource.BUILT_IN,
                true,
                Pack.Position.TOP));
    }

    private static final class Machine extends Block implements EntityBlock {
        Machine() {
            super(BlockBehaviour.Properties.of());
            registerDefaultState(defaultBlockState().setValue(ACTIVE, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(ACTIVE);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new Entity(pos, state);
        }
    }

    static final class Entity extends BlockEntity {
        CompoundTag data = new CompoundTag();

        @Nullable
        Throwable failure;

        /** Runs while it saves. */
        Runnable sideEffect = () -> {};

        int timesSaved;

        Entity(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            timesSaved++;
            sideEffect.run();
            if (failure != null) {
                throw SmokeGameTests.<RuntimeException>sneaky(failure);
            }
            tag.merge(data);
        }
    }
}
