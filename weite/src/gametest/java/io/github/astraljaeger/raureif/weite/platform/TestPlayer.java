package io.github.astraljaeger.raureif.weite.platform;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** A player who has really joined, and what the server tells him. He leaves when the test world is closed. */
final class TestPlayer {
    final ServerPlayer player;
    private final EmbeddedChannel channel;

    TestPlayer(TestLevels levels, ServerLevel level, String name, BlockPos pos) {
        GameProfile profile = profile(name);
        Connection network = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(network);
        NetworkRegistry.configureMockConnection(network);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        player = new ServerPlayer(levels.server, level, profile, cookie.clientInformation());
        levels.later(() -> {
            if (levels.server.getPlayerList().getPlayer(profile.getId()) == player) {
                levels.server.getPlayerList().remove(player);
            } // else he has left already
            forget(levels.server, profile.getId());
        });
        levels.server.getPlayerList().placeNewPlayer(network, player, cookie);
        player.moveTo(pos, 0f, 0f);
    }

    static GameProfile profile(String name) {
        return new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)), name);
    }

    /** The server saves a player who leaves. */
    private static void forget(MinecraftServer server, UUID id) throws IOException {
        Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat"));
        Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat_old"));
        Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json"));
        Files.deleteIfExists(server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(id + ".json"));
    }

    /** The keys of the texts of this mod since the last time. */
    List<String> messages() {
        List<String> keys = new ArrayList<>();
        channel.runPendingTasks();
        for (Object sent = channel.readOutbound(); sent != null; sent = channel.readOutbound()) {
            if (sent instanceof Packet<?> packet
                    && packet instanceof ClientboundSystemChatPacket message
                    && message.content().getContents() instanceof TranslatableContents text
                    && text.getKey().contains(WeiteMod.ID)) {
                keys.add(text.getKey());
            }
        }
        return keys;
    }
}
