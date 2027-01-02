package io.github.astraljaeger.raureif.packtest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.registries.RegistryManager;

/**
 * A mod that only exists for the runs next to real mods of others. The tests are beside those of the Raureif mod that they are
 * about, in classes called {@code PackGameTests} and {@code PackWorldGameTests}, and only run here.
 */
@Mod(PacktestMod.ID)
public final class PacktestMod {
    public static final String ID = "raureif_packtest";

    /** Otherwise the runs would prove nothing. */
    private static void assertLoaded(GameTestHelper helper, List<String> mods) {
        mods.forEach(mod -> helper.assertTrue(ModList.get().isLoaded(mod), mod + " is missing"));
        helper.succeed();
    }

    @GameTestHolder("raureif_packtest_machines")
    @PrefixGameTestTemplate(false)
    public static final class Machines {
        @GameTest(template = "empty")
        public static void allModsAreThere(GameTestHelper helper) {
            assertLoaded(helper, List.of(System.getProperty("raureif.mods").split(",")));
            assertLoaded(helper, List.of(
                    "create", "mekanism", "mekanismgenerators", "immersiveengineering", "powah", "ironfurnaces", "enderio", "ae2",
                    "kubejs"));
        }
    }

    /** Cold Sweat switches the heat and cold of Hitze off, so it is not with the machines. */
    @GameTestHolder("raureif_packtest_coldsweat")
    @PrefixGameTestTemplate(false)
    public static final class ColdSweat {
        @GameTest(template = "empty")
        public static void allModsAreThere(GameTestHelper helper) {
            assertLoaded(helper, List.of(System.getProperty("raureif.mods").split(",")));
            assertLoaded(helper, List.of("cold_sweat", "raureif_bruecke_cold_sweat"));
        }
    }

    @GameTestHolder("raureif_packtest_world")
    @PrefixGameTestTemplate(false)
    public static final class World {
        @GameTest(template = "empty")
        public static void allModsAreThere(GameTestHelper helper) {
            assertLoaded(helper, List.of("terralith", "tectonic", "lithostitched"));
        }
    }

    /** The modpack "Raureif: Public Test" on a server, as its updater has installed it. */
    @GameTestHolder("raureif_packtest_pack")
    @PrefixGameTestTemplate(false)
    public static final class Pack {
        @GameTest(template = "empty")
        public static void allModsAreThere(GameTestHelper helper) {
            for (String mod : List.of("journeymap", "sodium", "iris", "cold_sweat")) {
                helper.assertFalse(ModList.get().isLoaded(mod), mod + " is on the server");
            }
            assertLoaded(helper, List.of(
                    "raureif_kern", "raureif_wetter", "raureif_hitze", "raureif_wasser", "raureif_dunst", "raureif_zeit", "raureif_weite",
                    "raureif_wege", "raureif_glut", "raureif_strom", "raureif_warte", "raureif_bruecke_create", "raureif_bruecke_kubejs",
                    "create", "mekanism", "mekanismgenerators", "immersiveengineering", "powah", "ironfurnaces", "enderio", "ae2",
                    "kubejs", "terralith", "tectonic", "lithostitched", "jei", "jade", "lithium", "ferritecore"));
        }

        /** The pack once had data of its own for it. The versions of Kern and Dunst in it must know it themselves. */
        @GameTest(template = "empty")
        public static void vibrationChamberHasSmokeAndHeat(GameTestHelper helper) {
            var chamber = ResourceKey.create(Registries.BLOCK, ResourceLocation.parse("ae2:vibration_chamber"));
            for (String map : List.of("raureif_dunst:emissions", "raureif_kern:heat_sources")) {
                var entries = RegistryManager.getDataMap(Registries.BLOCK, ResourceLocation.parse(map));
                helper.assertTrue(BuiltInRegistries.BLOCK.getData(entries, chamber) != null, "no entry in " + map);
            }
            helper.succeed();
        }

        /** Otherwise, nobody could say which version a report is about. */
        @GameTest(template = "empty")
        public static void playersSeeTheVersion(GameTestHelper helper) {
            var players = helper.getLevel().getServer().getPlayerList();
            var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "packtest-tester"), false);
            var player = new ServerPlayer(
                    helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            var network = new Connection(PacketFlow.SERVERBOUND);
            var channel = new EmbeddedChannel(network);
            NetworkRegistry.configureMockConnection(network);
            players.placeNewPlayer(network, player, cookie);
            channel.runPendingTasks();
            var sent = channel.outboundMessages();
            helper.assertTrue(
                    sent.stream().anyMatch(packet -> packet instanceof ClientboundSystemChatPacket message
                            && message.content().getContents() instanceof TranslatableContents text
                            && text.getKey().equals("rpt.welcome")
                            && text.getArgs()[0].equals(System.getProperty("raureif.packVersion"))),
                    "no version in " + sent);
            players.remove(player);
            helper.succeed();
        }
    }
}
