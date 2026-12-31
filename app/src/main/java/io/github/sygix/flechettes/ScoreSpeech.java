package io.github.sygix.flechettes;

import java.util.List;
import java.util.StringJoiner;

final class ScoreSpeech {
    private ScoreSpeech() {}

    static String proposed(Match match, ScoreInput input) {
        String call = points(input.total);
        if (!input.hits.isEmpty()) {
            StringJoiner darts = new StringJoiner(", ");
            for (ScoreInput.Hit hit : input.hits) darts.add(target(hit));
            call = darts.toString();
            if (!match.cricket()) call += ". Total, " + points(input.total);
        }
        return match.names.get(match.currentPlayer()) + ". " + call + ". Tu confirmes la volée ?";
    }

    static String recorded(Match match, Match.Turn turn) {
        String player = match.names.get(turn.player());
        String speech;
        if (match.cricket()) {
            speech = player + ", " + quantity(turn.marksAdded(), "marque");
            if (turn.scored() != 0) speech += " et " + points(turn.scored());
            speech += ".";
        } else {
            speech = turn.bust() ? "Volée annulée pour " + player + "."
                    : points(turn.scored()) + " pour " + player + ".";
        }
        if (match.winner() >= 0) return speech + " Partie gagnée.";
        if (match.cricket()) return speech + " À " + match.names.get(match.currentPlayer()) + ".";
        return speech + " " + nextX01(match, false);
    }

    static String finish(Match match) {
        if (match.winner() >= 0) return board(match);
        if (!match.cricket()) return nextX01(match, true);
        int player = match.currentPlayer();
        String name = match.names.get(player);
        StringJoiner open = new StringJoiner(", ");
        for (int i = 0; i < Match.CRICKET_TARGETS.length; i++) {
            int missing = 3 - match.marks[player][i];
            if (missing > 0) {
                int target = Match.CRICKET_TARGETS[i];
                open.add(quantity(missing, "marque") + " sur " + (target == 25 ? "la bulle" : "le " + target));
            }
        }
        int bestScore = 0;
        for (int score : match.scores) bestScore = Math.max(bestScore, score);
        int gap = bestScore - match.scores[player];
        String needed = open.length() == 0 ? "Toutes les cibles sont fermées."
                : "Il reste " + open + " pour fermer les cibles.";
        return name + ". " + needed + (gap == 0 ? "" : " Il manque " + points(gap) + " pour revenir au score de tête.");
    }

    private static String nextX01(Match match, boolean requested) {
        int player = match.currentPlayer();
        int remaining = match.scores[player];
        String cue = match.names.get(player) + ", " + remaining + " à faire.";
        List<ScoreInput.Hit> checkout = Checkout.route(remaining, match.doubleOut);
        if (checkout.isEmpty()) return requested ? cue + " Pas de sortie en trois fléchettes." : cue;
        StringJoiner darts = new StringJoiner(", puis ");
        for (ScoreInput.Hit hit : checkout) darts.add(target(hit));
        return cue + " Pour finir, " + darts + ".";
    }

    static String board(Match match) {
        StringBuilder speech = new StringBuilder("Tableau des scores. ").append(match.mode.label).append(". ");
        for (int i = 0; i < match.names.size(); i++) {
            speech.append(match.names.get(i)).append(", ").append(points(match.scores[i]));
            if (match.cricket()) {
                int closed = 0;
                for (int marks : match.marks[i]) {
                    if (marks == 3) closed++;
                }
                speech.append(", ").append(quantity(closed, "cible")).append(closed <= 1
                        ? " fermée sur sept" : " fermées sur sept");
            } else {
                speech.append(match.scores[i] <= 1 ? " restant" : " restants");
            }
            speech.append(". ");
        }
        if (match.winner() >= 0) {
            speech.append(match.names.get(match.winner())).append(" a remporté la partie.");
        } else {
            speech.append("Tour ").append(match.round()).append(". À ")
                    .append(match.names.get(match.currentPlayer())).append(" de jouer.");
        }
        return speech.toString();
    }

    private static String target(ScoreInput.Hit hit) {
        if (hit.number() == 0) return "raté";
        String multiplier = switch (hit.multiplier()) {
            case 3 -> "triple ";
            case 2 -> "double ";
            default -> "";
        };
        return multiplier + (hit.number() == 25 ? "bulle" : Integer.toString(hit.number()));
    }

    private static String points(int count) {
        return quantity(count, "point");
    }

    private static String quantity(int count, String noun) {
        return count + " " + noun + (count > 1 ? "s" : "");
    }
}
