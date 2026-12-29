package io.github.astraljaeger.raureif.dunst.platform;


import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * The air around a player.
 *
 * @param dimension for which this is true. The client can already be in another one.
 * @param thickness of the smoke that the player sees, from 0 to 100
 * @param stage of the chunk, as in {@link io.github.astraljaeger.raureif.dunst.domain.Stages}
 * @param acidRain whether it falls in this place
 */
record AirPayload(ResourceKey<Level> dimension, int thickness, int stage, boolean acidRain) implements CustomPacketPayload {
    static final Type<AirPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "air"));

    static final StreamCodec<FriendlyByteBuf, AirPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION),
            AirPayload::dimension,
            ByteBufCodecs.VAR_INT,
            AirPayload::thickness,
            ByteBufCodecs.VAR_INT,
            AirPayload::stage,
            ByteBufCodecs.BOOL,
            AirPayload::acidRain,
            AirPayload::new);

    boolean isClear() {
        return thickness == 0 && stage == 0 && !acidRain;
    }

    @Override
    public Type<AirPayload> type() {
        return TYPE;
    }
}
