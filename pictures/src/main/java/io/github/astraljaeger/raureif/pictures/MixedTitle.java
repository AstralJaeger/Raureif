package io.github.astraljaeger.raureif.pictures;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The title picture of the README, made of pictures from several runs. Does not start the game. See wiki/dev/taking-pictures.md. */
final class MixedTitle {
    private MixedTitle() {}

    /** @param args the folder for the result, and then one picture for each slice, from left to right */
    public static void main(String[] args) throws IOException {
        List<Picture> slices = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            slices.add(PictureFiles.read(Path.of(args[i])));
        }
        Picture title = Title.of(slices);
        Path folder = Files.createDirectories(Path.of(args[0]));
        if (title.width() == 2 * Title.WIDTH) {
            PictureFiles.writeJpeg(folder.resolve("title-village-large.jpg"), title);
            title = title.half();
        }
        PictureFiles.writeJpeg(folder.resolve("title-village.jpg"), title);
    }
}
