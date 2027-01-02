package io.github.astraljaeger.raureif.warte.platform;

import io.github.astraljaeger.raureif.warte.domain.Distance;
import io.github.astraljaeger.raureif.warte.domain.Reach;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** What a player reads on a station, as it was at the click. So nothing has to be sent afterwards, and a client has nothing to send back. */
record StationPage(List<Component> lines) implements CustomPacketPayload {
    static final Type<StationPage> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WarteMod.ID, "page"));

    static final StreamCodec<RegistryFriendlyByteBuf, StationPage> STREAM_CODEC =
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()).map(StationPage::new, StationPage::lines);

    /** More would not fit, and nobody has to plan farther. */
    private static final int MOST_OUTLOOKS = 2;

    @Override
    public Type<StationPage> type() {
        return TYPE;
    }

    static void show(ServerPlayer player, StationReading reading) {
        // Machines of other mods click too. Their players have no connection that one could ask for the channel.
        if (!player.isFakePlayer() && player.connection.hasChannel(TYPE)) {
            PacketDistributor.sendToPlayer(player, new StationPage(lines(reading)));
        }
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("screen.raureif_warte." + key, arguments);
    }

    private static String key(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    /** From the most important one on. */
    static List<Component> lines(StationReading reading) {
        if (reading.status() != StationReading.Status.WATCHING) {
            return List.of(text("blind." + key(reading.status())));
        }
        List<Component> lines = new ArrayList<>();
        List<StationReading.Outlook> outlooks =
                reading.outlooks().subList(0, Math.min(MOST_OUTLOOKS, reading.outlooks().size()));
        for (StationReading.Outlook each : outlooks) {
            if (each.distance() != Distance.LATER) {
                lines.add(text("outlook." + (each.reachesHere() ? key(each.distance()) : "elsewhere"), each.name()));
                continue;
            }
            lines.add(text("later." + key(each.kind())));
            if (!each.reachesHere()) {
                lines.add(text("passes_by"));
            }
        }
        if (!outlooks.isEmpty() && outlooks.getLast().distance() == Distance.LATER) {
            lines.add(text("unsure"));
        }
        boolean isNew = outlooks.isEmpty() && reading.reach() < Reach.DAY / 4 && !reading.isFarthest();
        if (outlooks.isEmpty()) {
            lines.add(text(isNew ? "new" : "calm"));
        }
        lines.add(text(
                reading.isFarthest() || isNew ? "reach" : "reach.learning", text("reach." + reach(reading.reach()))));
        if (reading.isFarthest() && !reading.hasBarometer()) {
            lines.add(text("barometer"));
        }
        lines.add(text(reading.hasSignal() ? "signal.on" : "signal.off"));
        return lines;
    }

    /** In words, and never more than it is. */
    private static String reach(long ticks) {
        long days = ticks / Reach.DAY;
        return days >= 3 ? "three_days" : days == 2 ? "two_days" : days == 1 ? "a_day" : ticks >= Reach.DAY / 2 ? "half_a_day" : "less";
    }
}
