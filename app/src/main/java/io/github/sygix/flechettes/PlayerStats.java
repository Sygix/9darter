package io.github.sygix.flechettes;

import java.util.ArrayList;
import java.util.List;

final class PlayerStats {
    record Round(Match.Turn turn, double average, int cumulative) {}

    final List<Round> rounds = new ArrayList<>();
    int scored;
    int marks;
    int best;
    int bestRound;
    int busts;
    int hundreds;
    int bigScores;
    int maximums;
    int bestMarks;
    int closed;
    int recent;
    int firstThree;

    PlayerStats(Match match, int player) {
        for (int count : match.marks[player]) {
            if (count == 3) closed++;
        }
        for (Match.Turn turn : match.turns()) {
            if (turn.player() != player) continue;
            int value = turn.scored();
            scored += value;
            marks += turn.marksAdded();
            bestMarks = Math.max(bestMarks, turn.marksAdded());
            if (rounds.isEmpty() || value > best) {
                best = value;
                bestRound = turn.round();
            }
            if (turn.bust()) busts++;
            if (value >= 100) hundreds++;
            if (value >= 140) bigScores++;
            if (value == 180) maximums++;
            if (rounds.size() < 3) firstThree += value;
            recent += value;
            if (rounds.size() >= 3) recent -= rounds.get(rounds.size() - 3).turn().scored();
            rounds.add(new Round(turn, (double) scored / (rounds.size() + 1), scored));
        }
    }

    double average() {
        return rounds.isEmpty() ? 0 : (double) scored / rounds.size();
    }
}
