package io.github.astraljaeger.raureif.kern.platform;

import io.github.astraljaeger.raureif.kern.platform.KernClientConfig.HudPosition;

/**
 * Where the season and the lines of other mods are drawn, in scaled pixels. Sizes are those of the vanilla HUD.
 *
 * <p>Must not use client classes, so that it can be tested on a server.
 */
final class HudLayout {
    static final int ICON_SIZE = 16;

    /** From the left edge of the icon to the text. */
    static final int ICON_WIDTH = ICON_SIZE + 3;

    /** From the top of the icon to the text, which is 8 pixels high. */
    static final int TEXT_OFFSET = 4;

    /** From one line to the next. */
    static final int LINE_HEIGHT = ICON_SIZE + 2;

    private static final int MARGIN = 2;

    /** Below the two rows of effect icons, which end at 51. */
    private static final int BELOW_EFFECTS = 54;

    /**
     * From the bottom of the screen. The chat ends at 40, its line for delayed messages at 31, and the slot for the
     * off hand starts at 23.
     */
    private static final int BELOW_CHAT = 31;

    /** From the middle of the screen to the left end of the hearts, the experience bar and the hotbar. */
    private static final int HALF_HOTBAR = 91;

    /** Height of the season with some space below it. */
    private static final int SEASON_HEIGHT = 12;

    private HudLayout() {}

    /** @param contentWidth width of the text, with the icon if there is one */
    static int x(HudPosition position, int screenWidth, int contentWidth) {
        return position == HudPosition.TOP_RIGHT ? screenWidth - contentWidth - MARGIN : MARGIN;
    }

    static int seasonY(HudPosition position, int screenWidth, int screenHeight, int textWidth) {
        return isAtBottom(position, screenWidth, textWidth) ? screenHeight - BELOW_CHAT : top(position);
    }

    /**
     * Top of the first line below the season. There is no room for more than the season at the bottom left, so the other
     * lines are at the top left then.
     *
     * @param seasonWidth width of its text, or 0 if it is not shown
     */
    static int linesY(HudPosition position, int screenWidth, int seasonWidth) {
        boolean belowSeason = seasonWidth > 0 && !isAtBottom(position, screenWidth, seasonWidth);
        return top(position) + (belowSeason ? SEASON_HEIGHT : 0);
    }

    private static int top(HudPosition position) {
        return position == HudPosition.TOP_RIGHT ? BELOW_EFFECTS : MARGIN;
    }

    /** In a narrow window the season would run into the hearts, so it stays at the top left there. */
    private static boolean isAtBottom(HudPosition position, int screenWidth, int textWidth) {
        return position == HudPosition.BOTTOM_LEFT && MARGIN + textWidth <= screenWidth / 2 - HALF_HOTBAR;
    }
}
