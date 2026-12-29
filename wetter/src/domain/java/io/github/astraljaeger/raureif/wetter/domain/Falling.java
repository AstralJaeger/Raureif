package io.github.astraljaeger.raureif.wetter.domain;

/** What comes down from the sky, as far as it matters for the snow on the ground. Where it is warm, it is rain. */
public enum Falling {
    NOTHING,
    USUAL,
    /** In a blizzard. */
    HEAVY
}
