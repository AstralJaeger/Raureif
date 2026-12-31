package io.github.astraljaeger.raureif.pictures;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.function.Predicate;

/**
 * A picture together with what is in it.
 *
 * @param places evenly over the picture, line by line. Two shots of the same view have the same ones in the same order.
 */
record Shot(String name, Picture picture, List<Place> places) {
    long count(Predicate<Place> what) {
        return places.stream().filter(what).count();
    }

    /** Places in each line. */
    int columns() {
        return (int) count(place -> place.y() == places.getFirst().y());
    }

    /** From 0 to 1. 0 if there is nothing of what it is a part of. */
    double share(Predicate<Place> what, Predicate<Place> of) {
        return (double) count(of.and(what)) / Math.max(1, count(of));
    }

    /** @param value of a colour */
    double average(Predicate<Place> what, IntToDoubleFunction value) {
        return places.stream()
                .filter(what)
                .mapToDouble(place -> value.applyAsDouble(colour(place)))
                .average()
                .orElse(0);
    }

    double averageDetail(Predicate<Place> what) {
        return places.stream().filter(what).mapToInt(Place::detail).average().orElse(0);
    }

    int colour(Place place) {
        return picture.at(place.x(), place.y());
    }

    /**
     * How much is still to be seen: the average difference in brightness between neighbours in a line. Fog makes it small.
     *
     * @param what both neighbours must be
     */
    double contrast(Predicate<Place> what) {
        double sum = 0;
        int count = 0;
        for (int i = 1; i < places.size(); i++) {
            Place left = places.get(i - 1);
            Place right = places.get(i);
            if (left.y() == right.y() && what.test(left) && what.test(right)) {
                sum += Math.abs(Picture.brightness(colour(left)) - Picture.brightness(colour(right)));
                count++;
            }
        }
        return sum / Math.max(1, count);
    }

    /**
     * The largest group of places that lie side by side.
     *
     * @param what for each place whether it can belong to one, in the same order
     */
    int largestArea(boolean[] what) {
        int columns = columns();
        boolean[] left = what.clone();
        int largest = 0;
        for (int start = 0; start < left.length; start++) {
            Deque<Integer> next = new ArrayDeque<>();
            next.add(start);
            int size = 0;
            while (!next.isEmpty()) {
                int i = next.remove();
                if (!left[i]) {
                    continue;
                }
                left[i] = false;
                size++;
                if (i % columns > 0) {
                    next.add(i - 1);
                }
                if (i % columns < columns - 1) {
                    next.add(i + 1);
                }
                if (i >= columns) {
                    next.add(i - columns);
                }
                if (i + columns < left.length) {
                    next.add(i + columns);
                }
            }
            largest = Math.max(largest, size);
        }
        return largest;
    }

    /** Only the places for which something is true in this shot and in the later one, as two shots with only those. */
    Shot[] both(Shot later, BiPredicate<Place, Place> what) {
        List<Place> before = new ArrayList<>();
        List<Place> after = new ArrayList<>();
        for (int i = 0; i < places.size(); i++) {
            if (what.test(places.get(i), later.places.get(i))) {
                before.add(places.get(i));
                after.add(later.places.get(i));
            }
        }
        return new Shot[] {new Shot(name, picture, before), new Shot(later.name, later.picture, after)};
    }
}
