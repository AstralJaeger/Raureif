package io.github.astraljaeger.raureif.kern.api;

import org.jetbrains.annotations.ApiStatus;

/**
 * The date of a world. All numbers start at 1.
 *
 * @param season current season
 * @param dayOfSeason day within the season
 * @param seasonLength number of days in a season, set by the server
 * @param dayOfYear day within the year
 * @param year goes up on each day 1 of spring, and is 1 in a new world
 */
@ApiStatus.Experimental
public record SeasonInfo(Season season, int dayOfSeason, int seasonLength, int dayOfYear, long year) {}
