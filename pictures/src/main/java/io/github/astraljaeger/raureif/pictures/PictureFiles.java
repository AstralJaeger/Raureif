package io.github.astraljaeger.raureif.pictures;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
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

    /**
     * A moving picture that starts again and again. Each one in it has colours of its own, at most 256.
     *
     * @param delay from one to the next, in hundredths of a second
     */
    static void writeGif(Path file, List<Picture> pictures, int delay) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(file.toFile())) {
            writer.setOutput(output);
            writer.prepareWriteSequence(null);
            for (Picture picture : pictures) {
                BufferedImage image = image(picture);
                IIOMetadata data = writer.getDefaultImageMetadata(new ImageTypeSpecifier(image), null);
                IIOMetadataNode root = (IIOMetadataNode) data.getAsTree(data.getNativeMetadataFormatName());
                IIOMetadataNode control = new IIOMetadataNode("GraphicControlExtension");
                control.setAttribute("disposalMethod", "none");
                control.setAttribute("userInputFlag", "FALSE");
                control.setAttribute("transparentColorFlag", "FALSE");
                control.setAttribute("transparentColorIndex", "0");
                control.setAttribute("delayTime", Integer.toString(delay));
                root.appendChild(control);
                IIOMetadataNode again = new IIOMetadataNode("ApplicationExtension");
                again.setAttribute("applicationID", "NETSCAPE");
                again.setAttribute("authenticationCode", "2.0");
                again.setUserObject(new byte[] {1, 0, 0}); // for ever
                IIOMetadataNode extensions = new IIOMetadataNode("ApplicationExtensions");
                extensions.appendChild(again);
                root.appendChild(extensions);
                data.setFromTree(data.getNativeMetadataFormatName(), root);
                writer.writeToSequence(new IIOImage(image, null, data), null);
            }
            writer.endWriteSequence();
        } finally {
            writer.dispose();
        }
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
