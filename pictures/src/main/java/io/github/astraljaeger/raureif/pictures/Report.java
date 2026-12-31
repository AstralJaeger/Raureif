package io.github.astraljaeger.raureif.pictures;

import com.mojang.logging.LogUtils;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import org.slf4j.Logger;

/** All files that are left at the end: the pictures, and what there is to say about them. */
final class Report {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final float QUALITY = 0.9f;

    private final Path folder;
    private final List<String> lines = new ArrayList<>();

    Report(Path folder) {
        this.folder = folder;
    }

    void say(String line) {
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

    /** A picture for the README. Smaller than the usual format, which makes no difference to see. */
    void publish(String name, Picture picture) {
        BufferedImage image = new BufferedImage(picture.width(), picture.height(), BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, picture.width(), picture.height(), picture.colours(), 0, picture.width());
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ImageOutputStream file = ImageIO.createImageOutputStream(file("publish/" + name + ".jpg").toFile())) {
            ImageWriteParam settings = writer.getDefaultWriteParam();
            settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            settings.setCompressionQuality(QUALITY);
            writer.setOutput(file);
            writer.write(null, new IIOImage(image, null, null), settings);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            writer.dispose();
        }
    }
}
