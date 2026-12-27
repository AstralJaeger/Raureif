package io.github.astraljaeger.raureif.wetter.platform;

import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A hive as another mod could add it. It is not in the tag for resting hives, and only exists in development. */
@Mod(WetterMod.ID)
public final class TestHives {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(WetterMod.ID);

    static final DeferredBlock<BeehiveBlock> HIVE = BLOCKS.registerBlock(
            "gametest_hive", BeehiveBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.BEEHIVE));

    public TestHives(IEventBus modBus) {
        BLOCKS.register(modBus);
        modBus.addListener((BlockEntityTypeAddBlocksEvent event) -> event.modify(BlockEntityType.BEEHIVE, HIVE.get()));
    }
}
