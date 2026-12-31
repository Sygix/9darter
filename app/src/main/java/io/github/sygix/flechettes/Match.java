package io.github.sygix.flechettes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Match {
    enum Mode {
        X501("501", 501), X301("301", 301), CRICKET("Cricket", 0);

        final String label;
        final int start;

        Mode(String label, int start) {
            this.label = label;
            this.start = start;
        }
    }

    static final int[] CRICKET_TARGETS = {20, 19, 18, 17, 16, 15, 25};

    record Turn(int round, int player, ScoreInput input, int scored, int scoreAfter,
                int marksAdded, boolean bust) {}

    final Mode mode;
    final boolean doubleOut;
    final List<String> names;
    final int[] scores;
    final int[][] marks;
    private final List<Turn> turns = new ArrayList<>();
    private int winner = -1;

    Match(Mode mode, boolean doubleOut, List<String> names) {
        if (names.size() < 1 || names.size() > 4 || mode == Mode.CRICKET && names.size() < 2) {
            throw new IllegalArgumentException("Nombre de joueurs incompatible avec ce mode.");
        }
        this.mode = mode;
        this.doubleOut = doubleOut && mode != Mode.CRICKET;
        this.names = Collections.unmodifiableList(new ArrayList<>(names));
        scores = new int[names.size()];
        marks = new int[names.size()][CRICKET_TARGETS.length];
        resetBoard();
    }

    boolean cricket() {
        return mode == Mode.CRICKET;
    }

    int round() {
        return turns.size() / names.size() + 1;
    }

    int currentPlayer() {
        return turns.size() % names.size();
    }

    int winner() {
        return winner;
    }

    List<Turn> turns() {
        return Collections.unmodifiableList(new ArrayList<>(turns));
    }

    Turn lastTurn() {
        return turns.isEmpty() ? null : turns.get(turns.size() - 1);
    }

    void validate(ScoreInput input) {
        if (winner >= 0) throw new IllegalArgumentException("La partie est terminée.");
        if (cricket()) {
            if (input.hits.isEmpty()) throw new IllegalArgumentException("Indique les cibles touchées au Cricket.");
        } else if (doubleOut && input.total == scores[currentPlayer()] && input.hits.isEmpty()) {
            throw new IllegalArgumentException("Indique les fléchettes dans l’ordre pour vérifier le dernier double.");
        }
    }

    Turn apply(ScoreInput input) {
        validate(input);
        Turn turn = cricket() ? applyCricket(input) : applyX01(input);
        turns.add(turn);
        return turn;
    }

    void undo() {
        if (turns.isEmpty()) return;
        List<Turn> previous = new ArrayList<>(turns.subList(0, turns.size() - 1));
        turns.clear();
        resetBoard();
        for (Turn turn : previous) apply(turn.input());
    }

    Match beforeLastTurn() {
        if (turns.isEmpty()) throw new IllegalArgumentException("Aucune volée à corriger.");
        Match previous = new Match(mode, doubleOut, names);
        for (int i = 0; i < turns.size() - 1; i++) previous.apply(turns.get(i).input());
        return previous;
    }

    private Turn applyX01(ScoreInput input) {
        int player = currentPlayer();
        int remaining = scores[player];
        boolean bust;
        if (input.hits.isEmpty()) {
            remaining -= input.total;
            bust = remaining < 0 || doubleOut && remaining == 1;
        } else {
            bust = false;
            for (ScoreInput.Hit hit : input.hits) {
                remaining -= hit.points();
                bust = remaining < 0 || doubleOut && (remaining == 1
                        || remaining == 0 && hit.multiplier() != 2);
                if (bust || remaining == 0) break;
            }
        }
        int scored = bust ? 0 : scores[player] - remaining;
        scores[player] -= scored;
        if (scores[player] == 0) winner = player;
        return new Turn(round(), player, input, scored, scores[player], 0, bust);
    }

    private Turn applyCricket(ScoreInput input) {
        int player = currentPlayer();
        int before = scores[player];
        int added = 0;
        for (ScoreInput.Hit hit : input.hits) {
            int target = targetIndex(hit.number());
            if (target < 0) continue;
            int used = Math.min(3 - marks[player][target], hit.multiplier());
            marks[player][target] += used;
            added += used;
            int extra = hit.multiplier() - used;
            if (extra > 0 && isOpenForOpponent(player, target)) {
                scores[player] += extra * hit.number();
            }
            if (hasWonCricket(player)) {
                winner = player;
                break;
            }
        }
        return new Turn(round(), player, input, scores[player] - before, scores[player], added, false);
    }

    private boolean hasWonCricket(int player) {
        for (int count : marks[player]) {
            if (count < 3) return false;
        }
        for (int score : scores) {
            if (score > scores[player]) return false;
        }
        return true;
    }

    private boolean isOpenForOpponent(int player, int target) {
        for (int i = 0; i < names.size(); i++) {
            if (i != player && marks[i][target] < 3) return true;
        }
        return false;
    }

    private static int targetIndex(int number) {
        for (int i = 0; i < CRICKET_TARGETS.length; i++) {
            if (CRICKET_TARGETS[i] == number) return i;
        }
        return -1;
    }

    private void resetBoard() {
        winner = -1;
        java.util.Arrays.fill(scores, mode.start);
        for (int[] playerMarks : marks) java.util.Arrays.fill(playerMarks, 0);
    }
}
