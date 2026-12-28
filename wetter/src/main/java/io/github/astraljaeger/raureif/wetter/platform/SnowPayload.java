package io.github.astraljaeger.raureif.wetter.platform;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Tells a client whether rain falls as snow by temperature in a dimension. Without it, the client shows vanilla. */
record SnowPayload(ResourceKey<Level> dimension, boolean byTemperature) implements CustomPacketPayload {
    static final Type<SnowPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "snow"));

    static final StreamCodec<FriendlyByteBuf, SnowPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION),
            SnowPayload::dimension,
            ByteBufCodecs.BOOL,
            SnowPayload::byTemperature,
            SnowPayload::new);

    @Override
    public Type<SnowPayload> type() {
        return TYPE;
    }
}
