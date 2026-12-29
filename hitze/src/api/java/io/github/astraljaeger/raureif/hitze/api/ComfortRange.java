package io.github.astraljaeger.raureif.hitze.api;

import org.jetbrains.annotations.ApiStatus;

/** Temperatures in degrees Celsius that a player can stand without exposure, both limits included. */
@ApiStatus.Experimental
public record ComfortRange(float coldest, float hottest) {}
