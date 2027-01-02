package io.github.astraljaeger.raureif.benchmark;

import java.util.Arrays;
import java.util.List;

/**
 * A situation to measure.
 *
 * @param day of the season
 * @param rain whether it rains or snows, by command
 * @param event of Wetter that is started, or empty. Without Raureif, only its rain is there.
 * @param extra something that only happens here
 */
record Scenario(String name, String season, int day, boolean rain, String event, Extra extra) {
    enum Extra {
        NOTHING,
        /** 500 machines burn coal. */
        FACTORY,
        /** Buckets take water from 50 ponds that are nearly large enough to be endless. */
        PONDS,
        /** Glass roofs above all fields and animals, with 200 campfires. */
        CAMPFIRES,
        /** The same roofs with 200 devices of Kern's API. */
        DEVICES,
        /** 3,000 devices, each in a hut of its own, and each player changes the wall of one of them once per second. */
        HUTS,
        /** The same with devices that draw as much as their hut needs. */
        ELECTRIC_HUTS,
        /** 3,000 weather stations that see three days ahead. On the last day, they need the plan of the next season. */
        STATIONS,
        /** 1,000 pipes of Glut with 200 sprinklers, and each player takes away or puts back one pipe every 10 seconds. */
        RAINWATER,
        /** Half of the players fly over land that they have last seen in another season. */
        TRAVEL
    }

    private static final List<Scenario> ALL = List.of(
            new Scenario("Summer, clear", "summer", 6, false, "", Extra.NOTHING),
            new Scenario("Winter, snowfall", "winter", 18, true, "", Extra.NOTHING),
            new Scenario("Blizzard", "winter", 18, true, "blizzard", Extra.NOTHING),
            new Scenario("Thaw in spring", "spring", 20, false, "", Extra.NOTHING),
            new Scenario("Heatwave and drought", "summer", 18, false, "heatwave", Extra.NOTHING),
            new Scenario("Hail over crops", "summer", 10, true, "hail", Extra.NOTHING),
            new Scenario("Factory with 500 machines, rain", "fall", 10, true, "", Extra.FACTORY),
            new Scenario("50 nearly large ponds", "summer", 6, false, "", Extra.PONDS),
            new Scenario("Greenhouses with 200 campfires", "winter", 18, false, "", Extra.CAMPFIRES),
            new Scenario("Greenhouses with 200 devices", "winter", 18, false, "", Extra.DEVICES),
            new Scenario("3000 devices in huts", "winter", 18, false, "", Extra.HUTS),
            new Scenario("3000 electric devices in huts", "winter", 18, false, "", Extra.ELECTRIC_HUTS),
            new Scenario("3000 weather stations", "winter", 36, false, "", Extra.STATIONS),
            new Scenario("1000 pipes and 200 sprinklers", "summer", 6, false, "", Extra.RAINWATER),
            new Scenario("Travel in winter", "winter", 18, true, "", Extra.TRAVEL),
            new Scenario("Travel in summer", "summer", 6, false, "", Extra.TRAVEL));

    /** @param names parts of names, divided by commas. Nothing for all. */
    static List<Scenario> named(String names) {
        List<String> wanted = Arrays.stream(names.split(",")).map(String::strip).toList();
        return ALL.stream()
                .filter(scenario -> wanted.stream().anyMatch(name -> scenario.name.toLowerCase().contains(name.toLowerCase())))
                .toList();
    }

    /** Hail only lasts for some minutes, so it must not begin before everything else has settled. */
    boolean startsLate() {
        return event.equals("hail");
    }
}
