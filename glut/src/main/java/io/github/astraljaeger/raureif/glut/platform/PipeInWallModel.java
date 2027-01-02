package io.github.astraljaeger.raureif.glut.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/** Draws the block around the pipe with its own model, whatever mod or resource pack that is from, and the ends of the cane on it. */
final class PipeInWallModel extends BakedModelWrapper<BakedModel> {
    /**
     * @param data of the model of the wall, for example for connected textures
     * @param hidden one bit for each side that the wall does not draw, such as glass beside the same glass
     */
    private record Wall(BlockState state, ModelData data, int hidden) {}

    private static final ModelProperty<Wall> WALL = new ModelProperty<>();

    PipeInWallModel(BakedModel ends) {
        super(ends);
    }

    private static BakedModel model(BlockState wall) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(wall);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        BlockState wall = data.get(PipeInWallEntity.WALL);
        if (wall == null || wall.isAir()) {
            return data;
        }
        int hidden = 0;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            BlockState beside = level.getBlockState(next);
            BlockState look = beside.getBlock() instanceof PipeInWallBlock ? PipeInWallBlock.wall(level, next) : beside;
            hidden |= wall.skipRendering(look, side) ? 1 << side.ordinal() : 0;
        }
        ModelData own = model(wall).getModelData(level, pos, wall, ModelData.EMPTY);
        return data.derive().with(WALL, new Wall(wall, own, hidden)).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        ChunkRenderTypeSet ends = super.getRenderTypes(state, random, data);
        Wall wall = data.get(WALL);
        return wall == null ? ends : ChunkRenderTypeSet.union(ends, model(wall.state).getRenderTypes(wall.state, random, wall.data));
    }

    @Override
    public List<BakedQuad> getQuads(
            @Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType layer) {
        Wall wall = data.get(WALL);
        if (wall == null) {
            return super.getQuads(state, side, random, data, layer);
        }
        List<BakedQuad> quads = new ArrayList<>();
        BakedModel around = model(wall.state);
        boolean isHidden = side != null && (wall.hidden >> side.ordinal() & 1) == 1;
        if (!isHidden && (layer == null || around.getRenderTypes(wall.state, random, wall.data).contains(layer))) {
            quads.addAll(around.getQuads(wall.state, side, random, wall.data, layer));
        }
        if (layer == null || super.getRenderTypes(state, random, data).contains(layer)) {
            quads.addAll(super.getQuads(state, side, random, data, layer));
        }
        return quads;
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        BlockState wall = data.get(PipeInWallEntity.WALL);
        return wall == null || wall.isAir() ? super.getParticleIcon(data) : model(wall).getParticleIcon(ModelData.EMPTY);
    }
}
