package io.github.sygix.flechettes;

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
        return match.names.get(match.currentPlayer()) + ". " + call + ". Dis valider ou corriger.";
    }

    static String recorded(Match match, Match.Turn turn) {
        String speech = match.names.get(turn.player()) + ". ";
        if (match.cricket()) {
            speech += points(turn.scored()) + " et " + quantity(turn.marksAdded(), "marque")
                    + " sur cette volée. Total, " + points(turn.scoreAfter()) + ".";
        } else {
            speech += turn.bust() ? "Volée annulée. " : "Score validé, " + points(turn.scored()) + ". ";
            speech += "Il reste " + points(turn.scoreAfter()) + ".";
        }
        if (match.winner() >= 0) return speech + " Tu remportes la partie.";
        return speech + " À " + match.names.get(match.currentPlayer()) + " de jouer.";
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
