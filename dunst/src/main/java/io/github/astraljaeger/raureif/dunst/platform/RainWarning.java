package io.github.astraljaeger.raureif.dunst.platform;


import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Tells a player about rain through smog. The client decides whether to show it.
 *
 * @param falling whether it is acid already, because the player or the smog came later than the rain
 */
record RainWarning(boolean falling) implements CustomPacketPayload {
    static final Type<RainWarning> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(DunstMod.ID, "rain_warning"));

    static final StreamCodec<FriendlyByteBuf, RainWarning> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, RainWarning::falling, RainWarning::new);

    Component text() {
        return Component.translatable("message.raureif_dunst.acid_rain." + (falling ? "falling" : "coming"));
    }

    @Override
    public Type<RainWarning> type() {
        return TYPE;
    }
}
