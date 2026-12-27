package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.wetter.domain.Season;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * How fast a crop grows under the open sky in each season, or a sapling anywhere, set by a datapack. Seasons that are
 * left out keep their usual speed, which differs between crops and saplings.
 */
record CropSpeeds(Optional<Float> spring, Optional<Float> summer, Optional<Float> fall, Optional<Float> winter) {
    /** Also the largest slowdown, so this speed always means vanilla speed. */
    static final float MAX_SPEED = 100f;

    static final Codec<CropSpeeds> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    speed("spring").forGetter(CropSpeeds::spring),
                    speed("summer").forGetter(CropSpeeds::summer),
                    speed("fall").forGetter(CropSpeeds::fall),
                    speed("winter").forGetter(CropSpeeds::winter))
            .apply(instance, CropSpeeds::new));

    /** Not synced, because only the server lets plants grow. */
    static final DataMapType<Block, CropSpeeds> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "crop_growth"), Registries.BLOCK, CODEC)
            .build();

    /** Speed from the data map, or the usual one if the crop has no entry. */
    static float outdoor(BlockState crop, Season season) {
        return speed(crop, season, season.cropSpeed());
    }

    /** Speed from the data map, or the usual one if the sapling has no entry. */
    static float sapling(BlockState sapling, Season season) {
        return speed(sapling, season, season.saplingSpeed());
    }

    private static float speed(BlockState plant, Season season, float usual) {
        CropSpeeds speeds = plant.getBlockHolder().getData(DATA_MAP);
        if (speeds == null) {
            return usual;
        }
        Optional<Float> own =
                switch (season) {
                    case SPRING -> speeds.spring;
                    case SUMMER -> speeds.summer;
                    case FALL -> speeds.fall;
                    case WINTER -> speeds.winter;
                };
        // Not orElse, which would create an object for the usual speed.
        return own.isPresent() ? own.get() : usual;
    }

    private static MapCodec<Optional<Float>> speed(String name) {
        return Codec.floatRange(0f, MAX_SPEED).optionalFieldOf(name);
    }
}
