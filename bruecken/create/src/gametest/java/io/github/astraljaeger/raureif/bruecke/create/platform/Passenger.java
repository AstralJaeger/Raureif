package io.github.astraljaeger.raureif.bruecke.create.platform;

import com.mojang.authlib.GameProfile;
import io.github.astraljaeger.raureif.hitze.api.SurroundingsEvent;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** A player with a real connection. Leaves on close, and nothing of it stays. */
final class Passenger implements AutoCloseable {
    final ServerPlayer player;
    private final GameTestHelper helper;
    private final MinecraftServer server;
    private final EmbeddedChannel channel;

    Passenger(GameTestHelper helper, int number) {
        this.helper = helper;
        server = helper.getLevel().getServer();
        String name = "passenger-" + number;
        GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(network);
        NetworkRegistry.configureMockConnection(network);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
        server.getPlayerList().placeNewPlayer(network, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.setInvulnerable(true);
    }

    /** What the server sends to the client while something happens. */
    List<Object> receives(Runnable something) {
        channel.outboundMessages().clear();
        something.run();
        return List.copyOf(channel.outboundMessages());
    }

    /** What the Brücke tells Hitze right now. */
    Aboard aboard() {
        SurroundingsEvent event = NeoForge.EVENT_BUS.post(new SurroundingsEvent(player));
        return new Aboard(event.hasRoof(), event.hasHeatSource());
    }

    void assertAboard(boolean roof, boolean heat, String what) {
        helper.assertValueEqual(aboard(), new Aboard(roof, heat), what + ", at " + player.position());
    }

    /** The advice of {@code /raureif warmth}, such as {@code good}, and the degrees that it feels like. */
    String warmth() {
        List<Component> lines = new ArrayList<>();
        CommandSource listener = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                lines.add(message);
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withSource(listener), "raureif warmth");
        String prefix = "commands.raureif_hitze.warmth.advice.";
        return lines.stream()
                        .map(line -> ((TranslatableContents) line.getContents()).getKey())
                        .filter(key -> key.startsWith(prefix))
                        .map(key -> key.substring(prefix.length()))
                        .findFirst()
                        .orElse("no advice in " + lines)
                + " "
                + ((TranslatableContents) lines.getFirst().getContents()).getArgs()[0];
    }

    @Override
    public void close() {
        player.stopRiding();
        server.getPlayerList().remove(player);
        UUID id = player.getUUID();
        try {
            for (Path file : List.of(
                    server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"),
                    server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"),
                    server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"),
                    server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"))) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
