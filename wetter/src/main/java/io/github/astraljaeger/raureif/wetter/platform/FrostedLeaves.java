package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.wetter.domain.FrostQuad;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * The model of leaves with hoarfrost on top. It draws what the game, a resource pack or another mod draws, and then the same sides
 * once more with frost on them. Where there is no frost, it only passes everything on.
 *
 * <p>The gaps in the textures are not empty, but almost: from far away, the game mixes them with the frost, which would be dark
 * otherwise. A little frost cannot be seen from there, and much makes a tree white.
 */
final class FrostedLeaves extends BakedModelWrapper<BakedModel> {
    /** @param sides one bit for each direction in which nothing hides the frost */
    private record Frost(int step, int sides) {}

    private static final ModelProperty<Frost> FROST = new ModelProperty<>();

    /** What the game chooses the variant of a block by, if a pack has several. */
    private static final ModelProperty<Long> SEED = new ModelProperty<>();

    private static final int STEPS = 2;
    private static final int ALL_SIDES = (1 << Direction.values().length) - 1;
    private static final Frost[] ALL = new Frost[STEPS * (ALL_SIDES + 1)];

    /** Never see-through, because shaders and Sodium would have to sort all of it. */
    private static final RenderType LAYER = RenderType.cutoutMipped();

    private static final ChunkRenderTypeSet ONLY_FROST = ChunkRenderTypeSet.of(LAYER);

    /** More only happens with models that make new sides each time. */
    private static final int MOST_KNOWN = 512;

    private static volatile boolean areThere;

    static {
        for (int i = 0; i < ALL.length; i++) {
            ALL[i] = new Frost(i / (ALL_SIDES + 1) + 1, i & ALL_SIDES);
        }
    }

    private final TextureAtlasSprite[] textures;
    private final List<Map<BakedQuad, BakedQuad>> known = List.of(new ConcurrentHashMap<>(), new ConcurrentHashMap<>());

    private FrostedLeaves(BakedModel model, TextureAtlasSprite[] textures) {
        super(model);
        this.textures = textures;
    }

    static boolean areThere() {
        return areThere;
    }

    /** Last of all mods, so that it is on top of what they have changed. */
    static void onModels(ModelEvent.ModifyBakingResult event) {
        areThere = WetterClientConfig.SPEC.isLoaded() && WetterClientConfig.HOARFROST.getAsBoolean();
        if (!areThere) {
            return;
        }
        Function<Material, TextureAtlasSprite> all = event.getTextureGetter();
        TextureAtlasSprite[] textures = new TextureAtlasSprite[STEPS];
        for (int i = 0; i < STEPS; i++) {
            textures[i] = all.apply(new Material(
                    InventoryMenu.BLOCK_ATLAS,
                    ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "block/hoarfrost_" + (i + 1))));
        }
        event.getModels().replaceAll((id, model) -> !id.variant().equals("inventory")
                        && BuiltInRegistries.BLOCK.getOptional(id.id()).filter(LeavesBlock.class::isInstance).isPresent()
                ? new FrostedLeaves(model, textures)
                : model);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        ModelData original = super.getModelData(level, pos, state, data);
        ClientLevel world = Minecraft.getInstance().level;
        int step = world == null ? 0 : HoarFrostOnScreen.step(world, pos);
        // Leaves in a train of Create, for example, are in a small world of their own.
        if (step == 0 || world.getBlockState(pos) != state) {
            return original;
        }
        int sides = openSides(level, pos);
        return sides == 0
                ? original
                : original.derive()
                        .with(FROST, ALL[(step - 1) * (ALL_SIDES + 1) + sides])
                        .with(SEED, state.getSeed(pos))
                        .build();
    }

    private static int openSides(BlockAndTintGetter level, BlockPos pos) {
        int sides = 0;
        BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
        for (Direction side : Direction.values()) {
            BlockState neighbour = level.getBlockState(near.setWithOffset(pos, side));
            boolean isHidden = neighbour.getBlock() instanceof LeavesBlock
                    || neighbour.isSolidRender(level, near)
                    || side == Direction.UP && neighbour.is(Blocks.SNOW);
            if (!isHidden) {
                sides |= 1 << side.ordinal();
            }
        }
        return sides;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        ChunkRenderTypeSet original = super.getRenderTypes(state, random, data);
        return !data.has(FROST) || original.contains(LAYER) ? original : ChunkRenderTypeSet.union(original, ONLY_FROST);
    }

    @Override
    public List<BakedQuad> getQuads(
            @Nullable BlockState state,
            @Nullable Direction side,
            RandomSource random,
            ModelData data,
            @Nullable RenderType layer) {
        Frost frost = data.get(FROST);
        if (frost == null || state == null || layer == null) {
            return super.getQuads(state, side, random, data, layer);
        }
        // Each question takes a number from the random source. Without the same start, the leaves would change with the frost.
        long seed = data.get(SEED);
        random.setSeed(seed);
        ChunkRenderTypeSet layers = super.getRenderTypes(state, random, data);
        random.setSeed(seed);
        List<BakedQuad> leaves = layers.contains(layer) ? super.getQuads(state, side, random, data, layer) : List.of();
        if (layer != LAYER || side != null && (frost.sides & 1 << side.ordinal()) == 0) {
            return leaves;
        }
        List<BakedQuad> below = leaves;
        if (!layers.contains(LAYER)) {
            // With "Fast" graphics, leaves are drawn as solid blocks, and the frost needs a layer of its own.
            below = new ArrayList<>();
            for (RenderType other : layers) {
                random.setSeed(seed);
                below.addAll(super.getQuads(state, side, random, data, other));
            }
        }
        List<BakedQuad> all = new ArrayList<>(leaves.size() + below.size());
        all.addAll(leaves);
        for (BakedQuad quad : below) {
            all.add(frosted(quad, frost.step));
        }
        return all;
    }

    private BakedQuad frosted(BakedQuad quad, int step) {
        Map<BakedQuad, BakedQuad> all = known.get(step - 1);
        BakedQuad frosted = all.get(quad);
        if (frosted == null) {
            TextureAtlasSprite texture = textures[step - 1];
            frosted = new BakedQuad(
                    FrostQuad.above(quad.getVertices(), area(quad.getSprite()), area(texture)),
                    -1,
                    quad.getDirection(),
                    texture,
                    quad.isShade(),
                    quad.hasAmbientOcclusion());
            if (all.size() < MOST_KNOWN) {
                all.put(quad, frosted);
            }
        }
        return frosted;
    }

    private static FrostQuad.Area area(TextureAtlasSprite texture) {
        return new FrostQuad.Area(texture.getU0(), texture.getU1(), texture.getV0(), texture.getV1());
    }
}
