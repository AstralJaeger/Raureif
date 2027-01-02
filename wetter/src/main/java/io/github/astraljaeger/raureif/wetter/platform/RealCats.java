package io.github.astraljaeger.raureif.wetter.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.model.CatModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Findus and Aristoteles are real. Findus is black, with a single white spot on his chest. Aristoteles is a brown tabby, lost his left
 * eye, and is a very old gentleman by now. Name a cat after one of them, with an underscore in front, and it looks like him. May they
 * always have a warm place by the fire.
 *
 * <p>Only the picture changes. The cat itself keeps its own coat, and has it back as soon as it gets another name.
 */
final class RealCats extends RenderLayer<Cat, CatModel<Cat>> {
    /**
     * @param coat of the game, or of a resource pack
     * @param marks our own few pixels, which lie on top of it
     */
    private record Look(ResourceLocation coat, ResourceLocation marks) {}

    private final Map<String, Look> looks = Map.of(
            "_Findus", look(CatVariant.ALL_BLACK, "findus"),
            "_Aristoteles", look(CatVariant.TABBY, "aristoteles"));

    private RealCats(RenderLayerParent<Cat, CatModel<Cat>> renderer) {
        super(renderer);
    }

    /** Another mod can have its own renderer for cats, with a model that our pixels do not fit. */
    static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        if (event.getRenderer(EntityType.CAT) instanceof CatRenderer renderer) {
            renderer.addLayer(new RealCats(renderer));
        }
    }

    private static Look look(ResourceKey<CatVariant> coat, String marks) {
        return new Look(
                BuiltInRegistries.CAT_VARIANT.getOrThrow(coat).texture(),
                ResourceLocation.fromNamespaceAndPath(WetterMod.ID, "textures/entity/cat/" + marks + ".png"));
    }

    /** With the model that has just drawn the cat, so it fits in every pose. The collar is a little larger, and stays above it. */
    @Override
    public void render(
            PoseStack pose,
            MultiBufferSource buffer,
            int light,
            Cat cat,
            float limbSwing,
            float limbSwingAmount,
            float partialTick,
            float age,
            float headYaw,
            float headPitch) {
        if (!cat.hasCustomName() || cat.isInvisible()) {
            return;
        }
        Look look = looks.get(cat.getCustomName().getString());
        if (look == null) {
            return;
        }
        if (!look.coat.equals(getTextureLocation(cat))) {
            renderColoredCutoutModel(getParentModel(), look.coat, pose, buffer, light, cat, -1);
        }
        renderColoredCutoutModel(getParentModel(), look.marks, pose, buffer, light, cat, -1);
    }
}
