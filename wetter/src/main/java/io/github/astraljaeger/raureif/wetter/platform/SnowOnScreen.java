package io.github.astraljaeger.raureif.wetter.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome.Precipitation;

/** Shows and plays rain as snow where it is cold. */
public final class SnowOnScreen {
    private SnowOnScreen() {}

    /**
     * Called by the mixin whenever something asks a biome for rain or snow: the game when it draws and plays them, but
     * also shaders and other mods.
     *
     * @param vanilla the answer of the game
     */
    public static Precipitation rainOrSnow(BlockPos pos, Precipitation vanilla) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        // In singleplayer, the server runs in the same game and asks its biomes on another thread.
        return level == null || !minecraft.isSameThread()
                ? vanilla
                : ClientSnow.onScreen(ClimateApi.get(), level, pos, vanilla);
    }
}
