package io.github.astraljaeger.raureif.hitze.platform;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.astraljaeger.raureif.hitze.domain.EdgeStrength;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Frost or a warm colour at the edge of the screen, with the textures of the game. It stands still, so the settings of the
 * game for distortion do not apply to it. It has a setting of its own instead.
 */
final class ScreenEdge implements LayeredDraw.Layer {
    private static final ResourceLocation FROST =
            ResourceLocation.withDefaultNamespace("textures/misc/powder_snow_outline.png");
    private static final ResourceLocation VIGNETTE = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");

    /** Below the texts, like the overlays of the game. */
    private static final int DEPTH = -90;

    /** Parts of green and blue that the heat takes away, which leaves orange. */
    private static final float LESS_GREEN = 0.45f;

    private static final float LESS_BLUE = 0.9f;

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        float exposure = ClientExposure.eased();
        // NeoForge hides only the vanilla layers with F1.
        if (exposure == 0 || player == null || minecraft.options.hideGui) {
            return;
        }
        float strength = EdgeStrength.of(exposure, HitzeClientConfig.SCREEN_EDGE.getAsInt());
        // In powder snow, the game draws the same frost. The stronger one is enough.
        if (strength == 0 || exposure < 0 && player.getPercentFrozen() >= strength) {
            return;
        }
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        if (exposure < 0) {
            RenderSystem.defaultBlendFunc();
            graphics.setColor(1f, 1f, 1f, strength);
            draw(graphics, FROST);
        } else {
            // As the game does at the world border: the texture is taken away from the picture.
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.ZERO,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                    GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ZERO);
            graphics.setColor(0f, LESS_GREEN * strength, LESS_BLUE * strength, 1f);
            draw(graphics, VIGNETTE);
            RenderSystem.defaultBlendFunc();
        }
        graphics.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void draw(GuiGraphics graphics, ResourceLocation texture) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        graphics.blit(texture, 0, 0, DEPTH, 0f, 0f, width, height, width, height);
    }
}
