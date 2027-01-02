package io.github.astraljaeger.raureif.pictures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntBinaryOperator;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
    void aFilmMovesAndStartsAgain(@TempDir Path folder) throws IOException {
        List<Picture> film = IntStream.range(0, 30).mapToObj(i -> paint((x, y) -> x >= i && x < i + 9 && y > 50 ? 0xFFFFFF : FOREST.at(x, y))).toList();
        assertEquals(List.of(), Checks.moving(film).problems());
        assertEquals(1, Checks.moving(Collections.nCopies(30, FOREST)).problems().size(), "nothing moves");
        Path file = folder.resolve("film.gif");
        PictureFiles.writeGif(file, film, 8);
        ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
        try (ImageInputStream input = ImageIO.createImageInputStream(file.toFile())) {
            reader.setInput(input);
            assertEquals(30, reader.getNumImages(true));
            assertEquals(0xFFFFFF, reader.read(20).getRGB(24, 80) & 0xFFFFFF);
            assertEquals(LEAF, reader.read(20).getRGB(5, 80) & 0xFFFFFF);
            IIOMetadata data = reader.getImageMetadata(20);
            IIOMetadataNode root = (IIOMetadataNode) data.getAsTree(data.getNativeMetadataFormatName());
            assertEquals("8", ((IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0)).getAttribute("delayTime"));
        } finally {
            reader.dispose();
        }
        assertTrue(new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1).contains("NETSCAPE2.0"), "it starts again");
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

    /** With an edge of three pixels of the game, and a few grey pixels somewhere else. */
    private static final Picture MENU = new Picture(400, 300, IntStream.range(0, 400 * 300)
            .map(i -> {
                int x = i % 400;
                int y = i / 400;
                boolean isIn = x >= 100 && x < 300 && y >= 50 && y < 200;
                boolean isGrey = x >= 106 && x < 294 && y >= 56 && y < 194;
                return isGrey || x == 7 && y < 40 ? 0xC6C6C6 : isIn ? 0xFFFFFF : LEAF;
            })
            .toArray());

    @Test
    void aWindowIsFoundWithItsEdge() {
        assertEquals(new Picture.Area(100, 50, 200, 150), MENU.window(2));
        assertThrows(IllegalStateException.class, () -> FOREST.window(2));
    }

    @Test
    void partsOfAPictureStayAsTheyAre() {
        Picture part = MENU.cut(new Picture.Area(100, 50, 200, 10));
        assertEquals(0xFFFFFF, part.at(0, 0));
        assertEquals(0xC6C6C6, part.at(6, 6));
        Picture both = part.above(MENU.cut(new Picture.Area(0, 0, 200, 3)));
        assertEquals(13, both.height());
        assertEquals(0xC6C6C6, both.at(7, 10), "the first line of the lower one");
    }

    /** At the corner of its part, and never outside of the picture. */
    @Test
    void numbersLieAtTheirParts() {
        List<Numbers.Part> parts = new ArrayList<>(List.of(new Numbers.Part(0, 0, 40)));
        for (int i = 2; i <= 10; i++) {
            parts.add(new Numbers.Part(30 * i, 250, 40));
        }
        Picture numbered = Numbers.on(MENU, parts, 2);
        assertEquals(0x14406E, numbered.at(2, 2), "the first one, in the upper left corner");
        assertEquals(LEAF, numbered.at(0, 0), "its corners are round");
        assertEquals(MENU.at(64, 256), numbered.at(64, 256), "one still sees the part");
        long changed = IntStream.range(0, 400 * 300).filter(i -> numbered.colours()[i] != MENU.colours()[i]).count();
        assertEquals(4 * (9 * (7 * 9 - 4) + 11 * 9 - 4), changed, "pixels of ten numbers");
    }

    /** As a temperature in a menu, with a picture of nine pixels before it. */
    @Test
    void numbersDoNotCoverWhatIsSmall() {
        Picture numbered = Numbers.on(MENU, List.of(new Numbers.Part(150, 100, 20)), 2);
        for (int i = 0; i < 400 * 300; i++) {
            int x = i % 400;
            int y = i / 400;
            boolean mayChange = x >= 136 && x < 150 && y >= 100 && y < 120;
            assertTrue(mayChange || numbered.colours()[i] == MENU.colours()[i], "at " + x + ", " + y);
        }
        assertEquals(0x14406E, numbered.at(138, 102));
    }
}
