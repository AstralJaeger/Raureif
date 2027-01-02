package io.github.astraljaeger.raureif.pictures;

/**
 * One pixel of a picture, and what is there by the blocks of the world, not by its colour. Knows nothing about the game.
 *
 * @param block its ID, or empty for the sky
 * @param detail layers of snow, how ripe a crop is from 0 to 100, or 1 for a block that burns, otherwise 0
 * @param distance from the camera in blocks
 * @param elevation degrees above the horizon
 */
record Place(
        int x,
        int y,
        String block,
        int detail,
        int blockX,
        int blockY,
        int blockZ,
        double distance,
        double elevation) {
    boolean isSky() {
        return block.isEmpty();
    }

    boolean isSnow() {
        return block.equals("minecraft:snow") || block.equals("minecraft:snow_block");
    }

    boolean isLeaves() {
        return block.endsWith("_leaves");
    }
}
