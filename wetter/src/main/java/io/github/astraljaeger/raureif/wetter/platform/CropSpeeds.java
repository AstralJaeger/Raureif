package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.astraljaeger.raureif.wetter.domain.Season;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * How fast a crop grows under the open sky in each season, set by a datapack. Seasons that are left out keep their
 * usual speed.
 */
record CropSpeeds(float spring, float summer, float fall, float winter) {
    /** Also the largest slowdown, so this speed always means vanilla speed. */
    static final float MAX_SPEED = 100f;

    static final Codec<CropSpeeds> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    speed("spring", Season.SPRING).forGetter(CropSpeeds::spring),
                    speed("summer", Season.SUMMER).forGetter(CropSpeeds::summer),
                    speed("fall", Season.FALL).forGetter(CropSpeeds::fall),
                    speed("winter", Season.WINTER).forGetter(CropSpeeds::winter))
            .apply(instance, CropSpeeds::new));

    /** Not synced, because only the server lets crops grow. */
    static final DataMapType<Block, CropSpeeds> DATA_MAP = DataMapType.builder(
                    ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "crop_growth"), Registries.BLOCK, CODEC)
            .build();

    /** Speed from the data map, or the usual one if the crop has no entry. */
    static float outdoor(BlockState crop, Season season) {
        CropSpeeds speeds = crop.getBlockHolder().getData(DATA_MAP);
        if (speeds == null) {
            return season.cropSpeed();
        }
        return switch (season) {
            case SPRING -> speeds.spring;
            case SUMMER -> speeds.summer;
            case FALL -> speeds.fall;
            case WINTER -> speeds.winter;
        };
    }

    private static MapCodec<Float> speed(String name, Season season) {
        return Codec.floatRange(0f, MAX_SPEED).optionalFieldOf(name, season.cropSpeed());
    }
}
