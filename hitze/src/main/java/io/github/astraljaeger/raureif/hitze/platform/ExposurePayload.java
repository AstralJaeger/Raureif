package io.github.astraljaeger.raureif.hitze.platform;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Tells a client the exposure of its player.
 *
 * @param value from -100 for cold to 100 for heat, in steps of 5
 * @param trend 1 while it gets worse, -1 while it gets better, and 0 while it stays the same
 */
record ExposurePayload(byte value, byte trend) implements CustomPacketPayload {
    static final Type<ExposurePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(HitzeMod.ID, "exposure"));

    static final StreamCodec<FriendlyByteBuf, ExposurePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BYTE, ExposurePayload::value, ByteBufCodecs.BYTE, ExposurePayload::trend, ExposurePayload::new);

    /** What a client assumes as long as it has not been told anything. */
    static final ExposurePayload NONE = new ExposurePayload((byte) 0, (byte) 0);

    @Override
    public Type<ExposurePayload> type() {
        return TYPE;
    }
}
