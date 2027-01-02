package io.github.astraljaeger.raureif.pictures;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

/** Pictures as files. Knows nothing about the game. */
final class PictureFiles {
    private static final float QUALITY = 0.9f;

    private PictureFiles() {}

    static Picture read(Path file) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        int width = image.getWidth();
        int[] colours = image.getRGB(0, 0, width, image.getHeight(), null, 0, width);
        Arrays.setAll(colours, i -> colours[i] & 0xFFFFFF);
        return new Picture(width, image.getHeight(), colours);
    }

    /** For menus, in which each pixel has to stay as it is. */
    static void writePng(Path file, Picture picture) throws IOException {
        ImageIO.write(image(picture), "png", file.toFile());
    }

    private static BufferedImage image(Picture picture) {
        BufferedImage image = new BufferedImage(picture.width(), picture.height(), BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, picture.width(), picture.height(), picture.colours(), 0, picture.width());
        return image;
    }

    /** Smaller than the usual format of the game, which makes no difference to see. */
    static void writeJpeg(Path file, Picture picture) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(file.toFile())) {
            ImageWriteParam settings = writer.getDefaultWriteParam();
            settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            settings.setCompressionQuality(QUALITY);
            writer.setOutput(output);
            writer.write(null, new IIOImage(image(picture), null, null), settings);
        } finally {
            writer.dispose();
        }
    }
}
