package io.github.sygix.flechettes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class BoardScan {
    static final int SIZE = 960;
    private static final int[] SECTORS = {20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5};
    // Model classes are boundaries on the outer double wire, clockwise from the 20.
    private static final int[] ANGLES = {45, 63, 117, 135, 225, 243, 297, 315};

    record Point(double x, double y) {
        double distance(Point other) {
            return Math.hypot(x - other.x, y - other.y);
        }
    }

    private final double[] projection;
    final List<Point> tips;

    private BoardScan(double[] projection, List<Point> tips) {
        this.projection = projection;
        this.tips = tips;
    }

    static BoardScan detect(float[][] anchors, float[][] candidates) {
        Point[] seen = new Point[8];
        Point[] targets = new Point[8];
        int visible = 0;
        for (int k = 0; k < seen.length; k++) {
            int best = 0;
            for (int i = 1; i < anchors[k].length; i++) {
                if (anchors[k][i] > anchors[k][best]) best = i;
            }
            if (anchors[k][best] < 0.75f) continue;
            double angle = Math.toRadians(ANGLES[k]);
            targets[k] = new Point(Math.sin(angle), -Math.cos(angle));
            seen[k] = new Point(anchors[8][best], anchors[9][best]);
            visible |= 1 << k;
        }

        // Try each four-point fit, then refine using all matching landmarks.
        int consensus = 0;
        double lowest = Double.POSITIVE_INFINITY;
        for (int mask = visible; mask != 0; mask = (mask - 1) & visible) {
            if (Integer.bitCount(mask) != 4) continue;
            double[] fit = solve(seen, targets, mask);
            if (fit == null) continue;
            double error = 0;
            int inliers = 0;
            for (int i = 0; i < seen.length; i++) {
                if (seen[i] == null) continue;
                double distance = project(fit, seen[i]).distance(targets[i]);
                if (distance < 0.035) inliers |= 1 << i;
                error += Math.min(0.035, distance);
            }
            if (Integer.bitCount(inliers) > Integer.bitCount(consensus)
                    || Integer.bitCount(inliers) == Integer.bitCount(consensus) && error < lowest) {
                consensus = inliers;
                lowest = error;
            }
        }
        if (Integer.bitCount(consensus) < 5) return null;
        double[] fit = solve(seen, targets, consensus);
        if (fit == null) return null;

        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < candidates[0].length; i++) {
            if (candidates[0][i] >= 0.70f) indices.add(i);
        }
        indices.sort(Comparator.comparingDouble((Integer i) -> candidates[0][i]).reversed());
        List<Point> tips = new ArrayList<>();
        for (int i : indices) {
            Point tip = new Point(candidates[1][i], candidates[2][i]);
            Point board = project(fit, tip);
            if (Math.hypot(board.x, board.y) > 1.35) continue;
            if (tips.stream().anyMatch(old -> old.distance(tip) < 4)) continue;
            tips.add(tip);
            if (tips.size() == 3) break;
        }
        return new BoardScan(fit, tips);
    }

    ScoreInput.Hit hit(Point image) {
        Point point = project(projection, image);
        return score(point.x * 170, point.y * 170);
    }

    static ScoreInput.Hit score(double x, double y) {
        double radius = Math.hypot(x, y);
        if (radius > 170) return new ScoreInput.Hit(0, 1);
        if (radius <= 15.9) return new ScoreInput.Hit(25, radius <= 6.35 ? 2 : 1);
        double angle = Math.toDegrees(Math.atan2(x, -y));
        int sector = SECTORS[(int) ((angle + 369) / 18) % 20];
        int multiplier = radius >= 162 ? 2 : radius >= 99 && radius <= 107 ? 3 : 1;
        return new ScoreInput.Hit(sector, multiplier);
    }

    private static Point project(double[] h, Point pixel) {
        double x = pixel.x / SIZE - 0.5;
        double y = pixel.y / SIZE - 0.5;
        double scale = h[6] * x + h[7] * y + 1;
        return new Point((h[0] * x + h[1] * y + h[2]) / scale,
                (h[3] * x + h[4] * y + h[5]) / scale);
    }

    // Image to board homography with h33 = 1. Solve the eight normal equations.
    private static double[] solve(Point[] pixels, Point[] board, int mask) {
        double[][] system = new double[8][9];
        for (int i = 0; i < pixels.length; i++) {
            if ((mask & (1 << i)) == 0) continue;
            double x = pixels[i].x / SIZE - 0.5;
            double y = pixels[i].y / SIZE - 0.5;
            double u = board[i].x;
            double v = board[i].y;
            accumulate(system, new double[]{x, y, 1, 0, 0, 0, -u*x, -u*y, u});
            accumulate(system, new double[]{0, 0, 0, x, y, 1, -v*x, -v*y, v});
        }
        for (int i = 0; i < 8; i++) {
            int pivot = i;
            for (int row = i + 1; row < 8; row++) {
                if (Math.abs(system[row][i]) > Math.abs(system[pivot][i])) pivot = row;
            }
            double[] temp = system[i];
            system[i] = system[pivot];
            system[pivot] = temp;
            double scale = system[i][i];
            if (Math.abs(scale) < 1e-10) return null;
            for (int j = i; j < 9; j++) system[i][j] /= scale;
            for (int row = 0; row < 8; row++) {
                if (row == i) continue;
                double factor = system[row][i];
                for (int j = i; j < 9; j++) system[row][j] -= factor * system[i][j];
            }
        }
        double[] result = new double[8];
        for (int i = 0; i < 8; i++) result[i] = system[i][8];
        return result;
    }

    private static void accumulate(double[][] system, double[] equation) {
        for (int i = 0; i < 8; i++) {
            for (int j = 0; j < 9; j++) system[i][j] += equation[i] * equation[j];
        }
    }
}
