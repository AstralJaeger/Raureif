package io.github.astraljaeger.raureif.pictures;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;

/** All files that are left at the end: the pictures, and what there is to say about them. */
final class Report {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Path folder;
    private final List<String> lines = new ArrayList<>();

    Report(Path folder) {
        this.folder = folder;
    }

    /** Also from the thread of the server. */
    synchronized void say(String line) {
        LOGGER.info("PICTURES {}", line);
        lines.add(line);
        // Each time, so that it is there if the game is ended from outside.
        try {
            Files.write(file("report.txt"), lines);
        } catch (IOException e) {
            LOGGER.error("The report could not be written", e);
        }
    }

    Path file(String name) throws IOException {
        Path file = folder.resolve(name);
        Files.createDirectories(file.getParent());
        return file;
    }

    /** A picture for the README. */
    void publish(String name, Picture picture) {
        try {
            PictureFiles.writeJpeg(file("publish/" + name + ".jpg"), picture);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @param delay in hundredths of a second */
    void publishFilm(String name, List<Picture> pictures, int delay) {
        try {
            PictureFiles.writeGif(file("publish/" + name + ".gif"), pictures, delay);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A picture of a menu for the guide. */
    void publishMenu(String name, Picture picture) {
        try {
            PictureFiles.writePng(file("publish/" + name + ".png"), picture);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
