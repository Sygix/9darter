package io.github.sygix.flechettes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

final class Checkout {
    private static final List<ScoreInput.Hit> PREFERRED_DOUBLES = doubles();
    private static final List<ScoreInput.Hit> SCORING_DARTS = darts();
    private static final ScoreInput.Hit[] BEST_DART = bestDarts();

    private Checkout() {}

    static List<ScoreInput.Hit> route(int remaining, boolean doubleOut) {
        if (remaining < 1 || remaining > (doubleOut ? 170 : 180)) return Collections.emptyList();
        if (!doubleOut && remaining < BEST_DART.length && BEST_DART[remaining] != null) {
            return Collections.singletonList(BEST_DART[remaining]);
        }
        List<ScoreInput.Hit> endings = doubleOut ? PREFERRED_DOUBLES : SCORING_DARTS;
        for (ScoreInput.Hit end : endings) {
            if (end.points() == remaining) return Collections.singletonList(end);
        }

        for (int setupMultiplier : new int[] {1, 3, 0}) {
            for (ScoreInput.Hit end : endings) {
                int setup = remaining - end.points();
                if (setup <= 0 || setup >= BEST_DART.length) continue;
                ScoreInput.Hit first = BEST_DART[setup];
                if (first != null && (setupMultiplier == 0
                        || first.multiplier() == setupMultiplier && first.number() != 25 && end.number() != 25)) {
                    return Arrays.asList(first, end);
                }
            }
        }

        for (ScoreInput.Hit end : endings) {
            for (ScoreInput.Hit first : SCORING_DARTS) {
                int middlePoints = remaining - first.points() - end.points();
                if (middlePoints > 0 && middlePoints < BEST_DART.length && BEST_DART[middlePoints] != null) {
                    return Arrays.asList(first, BEST_DART[middlePoints], end);
                }
            }
        }
        return Collections.emptyList();
    }

    private static List<ScoreInput.Hit> doubles() {
        int[] order = {20, 16, 18, 12, 10, 8, 14, 6, 4, 2, 1, 19, 17, 15, 13, 11, 9, 7, 5, 3, 25};
        List<ScoreInput.Hit> doubles = new ArrayList<>();
        for (int target : order) doubles.add(new ScoreInput.Hit(target, 2));
        return doubles;
    }

    private static List<ScoreInput.Hit> darts() {
        List<ScoreInput.Hit> darts = new ArrayList<>();
        for (int target = 20; target >= 1; target--) darts.add(new ScoreInput.Hit(target, 3));
        for (int target = 20; target >= 1; target--) darts.add(new ScoreInput.Hit(target, 1));
        darts.addAll(PREFERRED_DOUBLES.subList(0, 20));
        darts.add(new ScoreInput.Hit(25, 1));
        darts.add(new ScoreInput.Hit(25, 2));
        return darts;
    }

    private static ScoreInput.Hit[] bestDarts() {
        ScoreInput.Hit[] best = new ScoreInput.Hit[61];
        for (ScoreInput.Hit hit : SCORING_DARTS) {
            if (best[hit.points()] == null || hit.multiplier() == 1) best[hit.points()] = hit;
        }
        return best;
    }
}
