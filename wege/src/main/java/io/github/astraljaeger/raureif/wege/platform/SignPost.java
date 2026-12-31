package io.github.astraljaeger.raureif.wege.platform;

import io.github.astraljaeger.raureif.wege.domain.Compass;
import io.github.astraljaeger.raureif.wege.domain.Distance;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * A milestone with a sign of the game on it. It has no arrow, because that would be wrong when read from behind.
 *
 * @param faces where the front looks, in degrees as for players
 * @param kind the ID of the village
 * @param distance in blocks, already rounded
 */
record SignPost(int x, int z, float faces, ResourceLocation kind, Compass direction, int distance) {
    private static final String PREFIX = "sign." + WegeMod.ID + ".";

    static SignPost to(Villages.Village village, int x, int z, double facesX, double facesZ) {
        return new SignPost(
                x,
                z,
                (float) Math.toDegrees(Math.atan2(-facesX, facesZ)),
                village.kind(),
                Compass.towards(village.x() - x, village.z() - z),
                Distance.rounded(Distance.between(x, z, village.x(), village.z())));
    }

    List<Component> lines() {
        String place = PREFIX + "place." + kind.getNamespace() + "." + kind.getPath().replace('/', '.');
        return List.of(
                Texts.of(Texts.has(place) ? place : PREFIX + "place"),
                Texts.of(PREFIX + direction.name().toLowerCase(Locale.ROOT)),
                Texts.of(PREFIX + "distance", String.valueOf(distance)),
                Component.empty());
    }

    /** @param pos on top of the milestone */
    void place(WorldGenLevel level, BlockPos pos) {
        level.setBlock(
                pos,
                Blocks.OAK_SIGN
                        .defaultBlockState()
                        .setValue(StandingSignBlock.ROTATION, Mth.floor(faces * 16 / 360 + 0.5) & 15),
                2);
        BlockEntity sign = level.getBlockEntity(pos);
        if (sign != null) {
            sign.loadWithComponents(content(level.registryAccess()), level.registryAccess());
        }
    }

    private CompoundTag content(HolderLookup.Provider registries) {
        ListTag messages = new ListTag();
        lines().forEach(line -> messages.add(StringTag.valueOf(Component.Serializer.toJson(line, registries))));
        CompoundTag side = new CompoundTag();
        side.put("messages", messages);
        CompoundTag tag = new CompoundTag();
        tag.put("front_text", side);
        tag.put("back_text", side.copy());
        tag.putBoolean("is_waxed", true); // or somebody would clear it with a click
        return tag;
    }

    void save(CompoundTag tag) {
        CompoundTag sign = new CompoundTag();
        sign.putInt("x", x);
        sign.putInt("z", z);
        sign.putFloat("faces", faces);
        sign.putString("kind", kind.toString());
        sign.putString("direction", direction.name());
        sign.putInt("distance", distance);
        tag.put("sign", sign);
    }

    @Nullable
    static SignPost load(CompoundTag tag) {
        if (!tag.contains("sign")) {
            return null;
        }
        CompoundTag sign = tag.getCompound("sign");
        return new SignPost(
                sign.getInt("x"),
                sign.getInt("z"),
                sign.getFloat("faces"),
                ResourceLocation.parse(sign.getString("kind")),
                Compass.valueOf(sign.getString("direction")),
                sign.getInt("distance"));
    }
}
