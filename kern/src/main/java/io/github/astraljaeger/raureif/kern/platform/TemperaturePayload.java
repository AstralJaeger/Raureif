package io.github.astraljaeger.raureif.kern.platform;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Tells a client how the temperature around the player differs from the yearly average of the biomes. The client knows
 * those averages and the height itself.
 *
 * @param dimension where it applies, so that a client that has just travelled does not use it for the wrong one
 * @param offset degrees Celsius for season, night, modifiers and conditions together, at the position of the player
 * @param local how much of it comes from modifiers, which can be different a few blocks away, such as smoke
 */
record TemperaturePayload(ResourceKey<Level> dimension, float offset, float local, boolean altitudeCooling)
        implements CustomPacketPayload {
    static final Type<TemperaturePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(KernMod.ID, "temperature"));

    static final StreamCodec<FriendlyByteBuf, TemperaturePayload> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION),
            TemperaturePayload::dimension,
            ByteBufCodecs.FLOAT,
            TemperaturePayload::offset,
            ByteBufCodecs.FLOAT,
            TemperaturePayload::local,
            ByteBufCodecs.BOOL,
            TemperaturePayload::altitudeCooling,
            TemperaturePayload::new);

    TemperaturePayload {
        // It would stay in all later values, because they move there from the last one.
        if (!Float.isFinite(offset) || !Float.isFinite(local)) {
            throw new IllegalArgumentException("Not a temperature: " + offset + ", " + local);
        }
    }

    @Override
    public Type<TemperaturePayload> type() {
        return TYPE;
    }
}
