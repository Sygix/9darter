package io.github.sygix.flechettes;

import java.util.Arrays;
import java.util.List;

public final class ScoreChecks {
    public static void main(String[] args) {
        expect(ScoreInput.parse("cent quarante-sept points", false).total == 147, "total dicté");
        expect(ScoreInput.parse("soixante et onze", false).total == 71, "nombre composé");
        expect(ScoreInput.parse("triple vingt, double seize et bull", true).hits.size() == 3, "cibles dictées");
        expect(ScoreInput.parse("20 20 19", true).total == 59, "simples consécutifs");
        reject(() -> ScoreInput.parse("179", false));
        reject(() -> ScoreInput.parse("T20 D16 B 0", true));
        reject(() -> ScoreInput.parse("triple bull", true));
        reject(() -> ScoreInput.parse("triple vingt quatre", true));
        reject(() -> ScoreInput.parse("et", false));

        Match single = new Match(Match.Mode.X501, false, List.of("Solo"));
        play(single, "180", "180", "140");
        expect(single.scores[0] == 1, "reste de 1 en sortie directe");
        expect(single.apply(ScoreInput.parse("2", false)).bust(), "dépassement du score restant");
        play(single, "1");
        expect(single.winner() == 0, "victoire en 501");
        single.undo();
        expect(single.winner() == -1 && single.scores[0] == 1, "annulation de la victoire");

        Match doubles = new Match(Match.Mode.X301, true, Arrays.asList("A", "B"));
        play(doubles, "180", "0", "89", "0");
        expect(doubles.scores[0] == 32 && doubles.round() == 3, "ordre des tours");
        reject(() -> play(doubles, "32"));
        expect(doubles.apply(ScoreInput.parse("T10 S1", false)).bust(), "reste de 1 en double sortie");
        play(doubles, "0", "double seize");
        expect(doubles.winner() == 0, "victoire en 301 double sortie");

        Match cricket = new Match(Match.Mode.CRICKET, false, Arrays.asList("A", "B", "C"));
        play(cricket, "T20 D20", "T20", "T20");
        expect(cricket.scores[0] == 40, "marques surnuméraires");
        play(cricket, "T20 T19 T18");
        expect(cricket.scores[0] == 40, "cible fermée par tous");
        play(cricket, "T19 T18 T17", "0", "T17 T16 T15", "T16 T15 DB", "0", "DB B");
        expect(cricket.winner() == 0 && cricket.marks[0][6] == 3, "victoire au Cricket");
        cricket.undo();
        expect(cricket.winner() == -1 && cricket.marks[0][6] == 0, "annulation des marques");

        Match chase = new Match(Match.Mode.CRICKET, false, Arrays.asList("A", "B"));
        play(chase, "T20 T20 T20", "T19 T18 T17", "0", "T16 T15 DB", "0", "B");
        expect(chase.winner() == -1, "un joueur derrière peut fermer toutes ses cibles sans gagner");
        play(chase, "0", "T19 T19 S20");
        expect(chase.winner() == -1 && chase.scores[1] == 114, "le 20 déjà fermé ne donne pas de points");
        play(chase, "0", "S19 D20");
        expect(chase.winner() == 1 && chase.scores[1] == 133, "rattrapage après avoir fermé");

        for (String phrase : List.of("T20 D16 B", "simple 16", "raté", "double bull", "cent quarante")) {
            ScoreInput score = ScoreInput.parse(phrase, false);
            ScoreInput restored = ScoreInput.parse(score.encoded(), false);
            expect(score.total == restored.total && score.hits.equals(restored.hits), "sauvegarde " + phrase);
        }
        expect(VoiceCommand.parse("Oui, valide !") == VoiceCommand.CONFIRM, "confirmation orale");
        expect(VoiceCommand.parse("Corriger") == VoiceCommand.CORRECT, "correction orale");
        expect(VoiceCommand.parse("Annonce-moi le tableau des scores, s’il te plaît.") == VoiceCommand.SCORES,
                "demande de lecture du tableau");
        expect(VoiceCommand.parse("Peux-tu me donner les scores ?") == VoiceCommand.SCORES, "question orale");
        expect(VoiceCommand.parse("Ne valide pas") == VoiceCommand.NONE, "une négation ne confirme pas");
        expect(VoiceCommand.parse("Soixante points") == VoiceCommand.NONE, "un score reste une volée");
        expect(ScoreSpeech.proposed(cricket, ScoreInput.parse("T20 D16 B", true))
                .contains("triple 20, double 16, bulle"), "lecture des cibles au Cricket");
        expect(ScoreSpeech.board(cricket).contains("A, 40 points, 6 cibles fermées sur sept"),
                "lecture du tableau du Cricket");
        Match announced = new Match(Match.Mode.X501, false, Arrays.asList("A", "B"));
        Match.Turn scored = announced.apply(ScoreInput.parse("60", false));
        expect(ScoreSpeech.recorded(announced, scored).contains("Il reste 441 points. À B de jouer."),
                "annonce après validation");
        System.out.println("Vérifications des scores 501, 301, Cricket et de la dictée réussies.");
    }

    private static void play(Match match, String... inputs) {
        for (String input : inputs) match.apply(ScoreInput.parse(input, match.cricket()));
    }

    private static void expect(boolean result, String name) {
        if (!result) throw new AssertionError(name);
    }

    private static void reject(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Une saisie invalide a été acceptée.");
    }
}
