package io.github.astraljaeger.raureif.pictures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

class PictureTest {
    private static final int SIZE = 100;
    private static final int SKY = 0x78A7FF;
    private static final int LEAF = 0x2F4A2F;

    private static Picture paint(IntBinaryOperator colour) {
        int[] colours = new int[SIZE * SIZE];
        for (int i = 0; i < colours.length; i++) {
            colours[i] = colour.applyAsInt(i % SIZE, i / SIZE);
        }
        return new Picture(SIZE, SIZE, colours);
    }

    private static final Picture FOREST = paint((x, y) -> y < SIZE / 2 ? SKY : LEAF);

    @Test
    void aForestIsFine() {
        assertEquals(List.of(), FOREST.problems(0.7));
    }

    @Test
    void whatIsNoPictureIsFound() {
        assertEquals(2, paint((x, y) -> 0).problems(0.7).size(), "black, and only one colour");
        assertEquals(1, paint((x, y) -> SKY).problems(0.7).size(), "only sky");
        Picture muchSky = paint((x, y) -> y < 25 ? LEAF : SKY - x % 2);
        assertEquals(1, muchSky.problems(0.7).size(), "too much sky");
        assertEquals(0, muchSky.problems(0.8).size(), "as much as allowed");
    }

    /** The game paints them in pink and black, here in the shade. */
    @Test
    void missingTexturesAreFound() {
        Picture broken = paint((x, y) -> x < 8 && y < 8 ? ((x / 4 + y / 4) % 2 == 0 ? 0x940094 : 0) : FOREST.at(x, y));
        assertEquals(1, broken.problems(0.7).size());
        assertTrue(broken.problems(0.7).getFirst().contains("missing texture"));
    }

    @Test
    void missingModelsAreFoundInTheLog() {
        String bad = "[Worker/WARN]: Unable to load model: 'raureif_wetter:block/x' referenced from: y";
        String ours = "[Worker/WARN]: Missing textures in model raureif_bruecke_create:block/x:";
        String foreign = "[Worker/WARN]: Missing textures in model create:block/x:";
        assertEquals(List.of(bad, ours), LogCheck.problems(List.of("[Render thread/INFO]: Loaded 7 models", bad, ours, foreign)));
    }

    @Test
    void onlyOurErrorsCount() {
        String guard = "[Render thread/ERROR] [io.github.astraljaeger.raureif.kern.api.Guard/]: coolers are off";
        String recipe = "[Server thread/ERROR] [net.minecraft.world.item.crafting.RecipeManager/]: Parsing error raureif_glut:fan";
        assertEquals(List.of(guard, recipe), LogCheck.problems(List.of(
                guard,
                recipe,
                "[Render thread/INFO] [io.github.astraljaeger.raureif.kern.platform.KernMod/]: fine",
                "[Render thread/ERROR] [com.mojang.text2speech.Narrator/]: Error while loading the narrator",
                "[Render thread/ERROR] [some.other.Mod/]: cannot read /home/runner/work/Raureif/Raureif/pictures/build/x")));
    }
}
