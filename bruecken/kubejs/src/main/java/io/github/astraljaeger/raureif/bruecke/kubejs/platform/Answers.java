package io.github.astraljaeger.raureif.bruecke.kubejs.platform;

import dev.latvian.mods.kubejs.typings.Info;

/** What queries give back. Never names a class of a Raureif mod, which can be missing. */
public final class Answers {
    private Answers() {}

    @Info("A date.")
    public static final class Season {
        private final String season;
        private final int day;
        private final int length;
        private final int dayOfYear;
        private final long year;

        Season(String season, int day, int length, int dayOfYear, long year) {
            this.season = season;
            this.day = day;
            this.length = length;
            this.dayOfYear = dayOfYear;
            this.year = year;
        }

        @Info("spring, summer, fall or winter.")
        public String getSeason() {
            return season;
        }

        @Info("Day of the season, starting at 1.")
        public int getDay() {
            return day;
        }

        @Info("Days per season.")
        public int getLength() {
            return length;
        }

        @Info("Day of the year, starting at 1.")
        public int getDayOfYear() {
            return dayOfYear;
        }

        @Info("Starts at 1.")
        public long getYear() {
            return year;
        }

        @Override
        public String toString() {
            return "day " + day + " of " + length + " in " + season + ", year " + year;
        }
    }

    @Info("A weather event.")
    public static final class Weather {
        private final String type;
        private final long startsIn;
        private final long endsIn;

        /** @param startsIn below 0 if it has already started */
        Weather(String type, long startsIn, long endsIn) {
            this.type = type;
            this.startsIn = startsIn;
            this.endsIn = endsIn;
        }

        @Info("late_frost, early_frost, heatwave, blizzard, hail or thunderstorm.")
        public String getType() {
            return type;
        }

        @Info("Whether it has started. Otherwise it is only announced or planned.")
        public boolean isRunning() {
            return startsIn <= 0;
        }

        @Info("Ticks until it starts, 0 if it is running.")
        public long getStartsIn() {
            return Math.max(0, startsIn);
        }

        @Info("Ticks until it ends, if nobody ends it earlier.")
        public long getEndsIn() {
            return Math.max(0, endsIn);
        }

        @Override
        public String toString() {
            return type + (isRunning() ? ", ends in " : ", starts in " + getStartsIn() + " and ends in ") + getEndsIn() + " ticks";
        }
    }

    @Info("Temperatures in degrees Celsius that a player can stand.")
    public static final class Comfort {
        private final float coldest;
        private final float hottest;

        Comfort(float coldest, float hottest) {
            this.coldest = coldest;
            this.hottest = hottest;
        }

        public float getColdest() {
            return coldest;
        }

        public float getHottest() {
            return hottest;
        }

        @Override
        public String toString() {
            return coldest + " to " + hottest + " degrees";
        }
    }

    @Info("How many sources of water a chunk can still renew.")
    public static final class Reserve {
        private final float left;
        private final float most;

        Reserve(float left, float most) {
            this.left = left;
            this.most = most;
        }

        public float getLeft() {
            return left;
        }

        public float getMost() {
            return most;
        }

        @Override
        public String toString() {
            return left + " of " + most + " sources";
        }
    }
}
