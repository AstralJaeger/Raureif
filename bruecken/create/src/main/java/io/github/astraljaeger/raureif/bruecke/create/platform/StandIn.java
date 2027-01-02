package io.github.astraljaeger.raureif.bruecke.create.platform;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * A machine that does nothing, for a later Create that the real one does not fit to. Without it, all of them would be gone from the
 * world. It has the same states, so after an update of the Brücke, the machines run again.
 */
final class StandIn extends Block {
    StandIn(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition
                .any()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(BlockStateProperties.LIT, false)
                .setValue(BlockStateProperties.POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.LIT, BlockStateProperties.POWERED);
    }
}
