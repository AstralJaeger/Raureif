package io.github.astraljaeger.raureif.wasser.platform;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Tells a client whether there is a drought in the dimension of its player. */
record DroughtPayload(boolean active) implements CustomPacketPayload {
    static final Type<DroughtPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WasserMod.ID, "drought"));

    static final StreamCodec<FriendlyByteBuf, DroughtPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, DroughtPayload::active, DroughtPayload::new);

    @Override
    public Type<DroughtPayload> type() {
        return TYPE;
    }
}
