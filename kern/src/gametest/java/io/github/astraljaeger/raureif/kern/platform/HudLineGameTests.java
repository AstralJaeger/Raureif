package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.api.ClimateApi;
import io.github.astraljaeger.raureif.kern.api.HudLine;
import io.github.astraljaeger.raureif.kern.platform.KernClientConfig.HudPosition;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The HUD itself needs a client. These tests cover everything that decides what is drawn, and where. */
@GameTestHolder(KernMod.ID)
@PrefixGameTestTemplate(false)
public final class HudLineGameTests {
    private static final String TEMPLATE = "empty";

    /** The smallest screen of the game is 320 x 240. */
    private static final int[] WIDTHS = {320, 383, 384, 427, 480, 640, 960, 1920, 3840};

    /** This part of the API is for screens, so it may use everything. */
    private static final String CLIENT_API = "raureif/kern/api/client/";

    /** In a class file, a name ends with something that is not a letter. */
    private static final Pattern CLIENT_CLASS = Pattern.compile("net/minecraft/client/|net/neoforged/neoforge/client/|" + CLIENT_API
            + "|platform/(KernClient|SeasonHud)(?![A-Za-z])");

    private static final AtomicInteger ASKED_ON_SERVER = new AtomicInteger();
    private static boolean registeredOnServer;

    private HudLineGameTests() {}

    /** The rules from before there were other lines, written down again. */
    @GameTest(template = TEMPLATE)
    public static void seasonStaysWhereItWas(GameTestHelper helper) {
        for (int width : WIDTHS) {
            for (int text : new int[] {60, 99, 101, 130, 180}) {
                for (int height : new int[] {240, 270, 1080}) {
                    String where = " with text " + text + " on " + width + " x " + height;
                    assertSeason(helper, HudPosition.TOP_LEFT, width, height, text, 2, 2, where);
                    assertSeason(helper, HudPosition.TOP_RIGHT, width, height, text, width - text - 2, 54, where);
                    boolean fits = 2 + text <= width / 2 - 91;
                    assertSeason(
                            helper, HudPosition.BOTTOM_LEFT, width, height, text, 2, fits ? height - 31 : 2, where);
                }
            }
        }
        helper.succeed();
    }

    private static void assertSeason(
            GameTestHelper helper, HudPosition position, int width, int height, int text, int x, int y, String where) {
        helper.assertValueEqual(HudLayout.x(position, width, text), x, position + " x" + where);
        helper.assertValueEqual(HudLayout.seasonY(position, width, height, text), y, position + " y" + where);
    }

    @GameTest(template = TEMPLATE)
    public static void linesNeverCoverTheSeason(GameTestHelper helper) {
        for (HudPosition position : HudPosition.values()) {
            for (int width : WIDTHS) {
                for (int season : new int[] {0, 60, 101, 130, 180}) {
                    String where = position + " with season " + season + " on " + width;
                    int first = HudLayout.linesY(position, width, season);
                    int seasonY = HudLayout.seasonY(position, width, 240, season);
                    int top = position == HudPosition.TOP_RIGHT ? 54 : 2;
                    if (season > 0 && seasonY == top) {
                        // The letters are 8 high, with their shadow 9.
                        helper.assertTrue(first >= top + 9 + 2 && first <= top + 14, "below the season: " + where);
                    } else {
                        helper.assertValueEqual(first, top, "in the corner: " + where);
                    }
                    // Three lines must still be above the season and the chat bar at the bottom.
                    helper.assertTrue(first + 3 * HudLayout.LINE_HEIGHT < 240 - 31, "three lines fit: " + where);
                    int line = HudLayout.ICON_WIDTH + 120;
                    int x = HudLayout.x(position, width, line);
                    helper.assertTrue(x >= 2 && x + line <= width - 2, "inside of the screen: " + where);
                    helper.assertValueEqual(x == 2, position != HudPosition.TOP_RIGHT, "side: " + where);
                }
            }
        }
        helper.assertTrue(HudLayout.LINE_HEIGHT >= HudLayout.ICON_SIZE, "lines must not cover each other");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void linesAreSortedAndUnique(GameTestHelper helper) {
        HudLines lines = new HudLines();
        lines.register(id("wetter"), () -> line("second"));
        lines.register(id("hidden"), () -> null);
        lines.register(ResourceLocation.fromNamespaceAndPath("zzz_other_mod", "a"), () -> line("third"));
        lines.register(id("hitze"), () -> line("first"));
        helper.assertValueEqual(texts(lines), List.of("first", "second", "third"), "lines");
        assertThrows(helper, IllegalArgumentException.class, () -> lines.register(id("hitze"), () -> null));
        assertThrows(helper, NullPointerException.class, () -> lines.register(id("other"), null));
        assertThrows(helper, NullPointerException.class, () -> lines.register(null, () -> null));
        assertThrows(helper, NullPointerException.class, () -> new HudLine(null, Component.empty()));
        assertThrows(helper, NullPointerException.class, () -> new HudLine(id("icon"), null));
        helper.assertValueEqual(texts(lines), List.of("first", "second", "third"), "lines after the mistakes");
        helper.succeed();
    }

    /** The exposure of Hitze comes first, then the event of Wetter. Both together stay within the corner. */
    @GameTest(template = TEMPLATE)
    public static void linesOfHitzeAndWetterFit(GameTestHelper helper) {
        HudLines lines = new HudLines();
        lines.register(ResourceLocation.fromNamespaceAndPath("raureif_wetter", "event"), () -> line("event"));
        lines.register(ResourceLocation.fromNamespaceAndPath("raureif_hitze", "exposure"), () -> line("exposure"));
        helper.assertValueEqual(texts(lines), List.of("exposure", "event"), "order");
        for (HudPosition position : HudPosition.values()) {
            for (int width : WIDTHS) {
                for (int season : new int[] {0, 101, 180}) {
                    String where = position + " with season " + season + " on " + width;
                    int first = HudLayout.linesY(position, width, season);
                    int end = first + 2 * HudLayout.LINE_HEIGHT;
                    // The effect icons end at 51 at the right. Hearts and chat only begin in the lower half.
                    helper.assertTrue(position != HudPosition.TOP_RIGHT || first > 51, "below the effects: " + where);
                    helper.assertTrue(end <= 240 / 2, "in the upper half: " + where);
                    // About as wide as the longest text. A single letter is 6 wide at most.
                    int content = HudLayout.ICON_WIDTH + 20 * 6;
                    int x = HudLayout.x(position, width, content);
                    helper.assertTrue(
                            x + content < width / 2 - 8 || x > width / 2 + 8, "beside the crosshair: " + where);
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void brokenLineIsHidden(GameTestHelper helper) {
        for (Supplier<Throwable> error : List.<Supplier<Throwable>>of(
                IllegalStateException::new, NoClassDefFoundError::new, StackOverflowError::new)) {
            AtomicInteger asked = new AtomicInteger();
            HudLines lines = new HudLines();
            lines.register(id("a"), () -> line("before"));
            lines.register(id("b"), () -> {
                asked.incrementAndGet();
                throw HudLineGameTests.<RuntimeException>unchecked(error.get());
            });
            lines.register(id("c"), () -> line("after"));
            for (int frame = 0; frame < 5; frame++) {
                helper.assertValueEqual(texts(lines), List.of("before", "after"), "lines with " + error.get());
            }
            helper.assertValueEqual(asked.get(), 1, "questions to the broken line");
        }
        // The game is out of memory, which is not the fault of the line.
        HudLines lines = new HudLines();
        lines.register(id("a"), () -> {
            throw new OutOfMemoryError("from a test");
        });
        assertThrows(helper, OutOfMemoryError.class, () -> texts(lines));
        helper.succeed();
    }

    /** Kern must pass on the same object, so that a mod decides alone when there is a new text. */
    @GameTest(template = TEMPLATE)
    public static void lineIsNotCopied(GameTestHelper helper) {
        HudLine line = line("same");
        HudLines lines = new HudLines();
        lines.register(id("a"), () -> line);
        for (int frame = 0; frame < 3; frame++) {
            helper.assertTrue(lines.entries()[0].line() == line, "must be the same line");
            helper.assertTrue(lines.entries() == lines.entries(), "the list must not be copied for each frame");
        }
        helper.succeed();
    }

    /** The line stays registered until the game is closed, so it is only registered once. */
    @GameTest(template = TEMPLATE, batch = "hud_line")
    public static void serverAcceptsLinesButNeverAsks(GameTestHelper helper) {
        ResourceLocation id = id("gametest_server");
        if (!registeredOnServer) {
            registeredOnServer = true;
            ClimateApi.get().registerHudLine(id, () -> {
                ASKED_ON_SERVER.incrementAndGet();
                return null;
            });
        }
        assertThrows(
                helper, IllegalArgumentException.class, () -> ClimateApi.get().registerHudLine(id, () -> null));
        helper.runAfterDelay(20, () -> {
            helper.assertValueEqual(ASKED_ON_SERVER.get(), 0, "questions on a server");
            helper.succeed();
        });
    }

    /** A dedicated server crashes as soon as it loads a client class. */
    @GameTest(template = TEMPLATE)
    public static void onlyTheClientPartUsesClientClasses(GameTestHelper helper) throws IOException {
        Set<String> found = new TreeSet<>();
        Path tests = testClasses();
        for (var data : ModList.get().getModFileById(KernMod.ID).getFile().getScanResult().getClasses()) {
            String name = data.clazz().getInternalName();
            if (name.contains(CLIENT_API) || Files.exists(tests.resolve(name + ".class"))) {
                continue; // tests are in no jar
            }
            try (InputStream file = KernMod.class.getResourceAsStream("/" + name + ".class")) {
                String content = new String(file.readAllBytes(), StandardCharsets.ISO_8859_1);
                // Also those that only use our own client classes.
                if (CLIENT_CLASS.matcher(content).find()) {
                    found.add(name.substring(name.lastIndexOf('/') + 1));
                }
            }
        }
        helper.assertValueEqual(found, Set.of("KernClient", "SeasonHud"), "classes that use the client");
        helper.succeed();
    }

    /** The folder with this class and everything else from src/gametest. Gradle tells the game where each part of a mod is. */
    private static Path testClasses() {
        String self = HudLineGameTests.class.getName().replace('.', '/') + ".class";
        return Arrays.stream(System.getProperty("fml.modFolders").split(File.pathSeparator))
                .map(folder -> Path.of(folder.substring(folder.indexOf("%%") + 2)))
                .filter(folder -> Files.exists(folder.resolve(self)))
                .findFirst()
                .orElseThrow();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("raureif_kern_gametest", path);
    }

    private static HudLine line(String text) {
        return new HudLine(id("icon"), Component.literal(text));
    }

    private static List<String> texts(HudLines lines) {
        return new ArrayList<>(Arrays.stream(lines.entries())
                .map(HudLines.Entry::line)
                .filter(Objects::nonNull)
                .map(line -> line.text().getString())
                .toList());
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> E unchecked(Throwable error) throws E {
        throw (E) error;
    }

    private static void assertThrows(GameTestHelper helper, Class<? extends Throwable> expected, Runnable action) {
        try {
            action.run();
        } catch (Throwable e) {
            helper.assertTrue(expected.isInstance(e), "expected " + expected.getSimpleName() + ", but was " + e);
            return;
        }
        helper.fail("must throw " + expected.getSimpleName());
    }
}
