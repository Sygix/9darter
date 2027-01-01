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
        expect(ScoreSpeech.recorded(announced, scored).contains("60 points pour A. B, 501 à faire."),
                "annonce après validation et reste du joueur suivant");
        expect(NaturalVoice.score("Alors j’ai fait soixante-dix-huit sur cette volée.", false).total == 78,
                "phrase de score complète");
        expect(NaturalVoice.score("J'ai fait 70-18 sur cette volée.", false).total == 78,
                "nombre français séparé par la transcription");
        expect(NaturalVoice.score("Ça fait 60 pour moi, tu peux noter ça ?", false).total == 60,
                "demande de saisie complète");
        expect(NaturalVoice.score("Non, en fait j’ai fait cinquante.", false).total == 50, "score corrigé");
        expect(NaturalVoice.score("Non, c’était pas ça. J’ai fait quatre-vingt-dix.", false).total == 90,
                "correction avec une phrase d’introduction");
        expect(NaturalVoice.score("J’ai fini sur double seize.", false).hits.get(0).multiplier() == 2,
                "sortie sur double dictée");
        expect(NaturalVoice.score("J’ai touché deux fois le vingt et une fois le dix-neuf.", true).hits.size() == 3,
                "cibles répétées");
        for (String phrase : List.of("J’ai fais 3x triple 20", "trois fois triple vingt", "triple 20 trois fois",
                "3 × T20", "trois triples 20", "j’ai fait 3x triple20", "trois fois de triple vin", "triple 23 fois")) {
            ScoreInput repeated = NaturalVoice.score(phrase, false);
            expect(repeated.total == 180 && repeated.hits.size() == 3, "triples répétés " + phrase);
        }
        expect(NaturalVoice.score("deux fois double 16 et bull", true).hits.size() == 3,
                "volée mixte répétée au Cricket");
        reject(() -> NaturalVoice.score("4x triple 20", false));
        reject(() -> NaturalVoice.score("triple 13 fois", false));
        reject(() -> NaturalVoice.score("3x triple 20 puis double 16", false));
        expect(NaturalVoice.score("J’ai fait un triple vingt-puy en double-seize.", true).hits.size() == 2,
                "enchaînement de cibles dans la transcription");
        expect(NaturalVoice.score("J’ai fait un triple vingt, un double seize puis j’ai raté la dernière.", true)
                .hits.get(2).number() == 0, "fléchette ratée dans une phrase");
        expect(NaturalVoice.command("Oui c’est bien ça.") == VoiceCommand.CONFIRM, "confirmation libre");
        expect(NaturalVoice.command("Parfait, tu peux le noter.") == VoiceCommand.CONFIRM, "demande de confirmation");
        expect(NaturalVoice.command("On en est où ?") == VoiceCommand.SCORES, "question de tableau");
        expect(NaturalVoice.command("On fait une pause.") == VoiceCommand.STOP, "arrêt naturel");
        expect(NaturalVoice.command("En fait une pause.") == VoiceCommand.STOP, "arrêt après transcription");
        expect(NaturalVoice.command("Non, ce n’est pas ça.") == VoiceCommand.CORRECT, "refus naturel");
        expect(NaturalVoice.command("Ne valide pas le score.") == VoiceCommand.NONE, "négation");
        expect(NaturalVoice.command("Tu peux annuler le dernier score ?") == VoiceCommand.UNDO,
                "annulation sans bouton");
        expect(NaturalVoice.command("Combien il faut faire pour finir ?") == VoiceCommand.FINISH,
                "demande de finition");
        expect(NaturalVoice.correctsPrevious("En fait j’ai fait soixante")
                && !NaturalVoice.correctsPrevious("J’ai fait soixante"), "distinction entre correction et nouveau tour");
        ScoreInput replacement = NaturalVoice.score("Remplace la dernière volée par 50", false);
        Match corrected = announced.beforeLastTurn();
        corrected.apply(replacement);
        expect(announced.scores[0] == 441 && corrected.scores[0] == 451 && corrected.currentPlayer() == 1,
                "correction sans déplacer le prochain joueur");
        checkScan();
        checkStats();
        checkCheckout();
        checkAssistant();
        checkSpokenLists();
        reject(() -> NaturalVoice.score("Il me reste soixante.", false));
        reject(() -> NaturalVoice.score("Non, pas soixante.", false));
        checkSegmentation();
        System.out.println("Vérifications des scores 501, 301, Cricket et de la dictée réussies.");
    }

    private static void play(Match match, String... inputs) {
        for (String input : inputs) match.apply(ScoreInput.parse(input, match.cricket()));
    }

    private static void checkSegmentation() {
        short[] frame = new short[SpeechSegmenter.FRAME_SAMPLES];
        SpeechSegmenter segments = new SpeechSegmenter();
        for (int i = 0; i < 2_000; i++) {
            expect(segments.accept(frame, 0.1f) == SpeechSegmenter.State.WAITING, "bruit avant parole");
        }
        expect(segments.accept(frame, 0.85f) == SpeechSegmenter.State.WAITING, "bruit bref");
        expect(segments.accept(frame, 0.1f) == SpeechSegmenter.State.WAITING, "fin du bruit bref");
        segments.accept(frame, 0.8f);
        expect(segments.accept(frame, 0.8f) == SpeechSegmenter.State.SPEECH, "début de phrase");
        segments.accept(frame, 0.8f);
        for (int i = 1; i < 15; i++) {
            SpeechSegmenter.State state = segments.accept(frame, 0.05f);
            expect(state == (i == 8 ? SpeechSegmenter.State.PREVIEW : SpeechSegmenter.State.SPEECH),
                    "lecture anticipée pendant la pause");
        }
        expect(segments.accept(frame, 0.05f) == SpeechSegmenter.State.COMPLETE, "fin de phrase");
        expect(segments.utterance().length == 11 * frame.length, "pré-enregistrement et fin de phrase");
        segments.reset();
        for (int i = 0; i < 4; i++) segments.accept(frame, 0.85f);
        for (int i = 0; i < 11; i++) segments.accept(frame, 0.05f);
        expect(segments.accept(frame, 0.85f) == SpeechSegmenter.State.SPEECH && segments.resumedSpeech(),
                "la suite de la volée invalide la première lecture");
        for (int i = 0; i < 15; i++) segments.accept(frame, 0.05f);
        expect(segments.utterance().length == 20 * frame.length, "les deux fragments sont conservés");
        segments.reset();
        expect(segments.accept(frame, 0.1f) == SpeechSegmenter.State.WAITING, "réarmement continu");
    }

    private static void checkScan() {
        expect(BoardScan.score(0, 0).encoded().equals("DB"), "centre");
        expect(BoardScan.score(8, 0).encoded().equals("B"), "bull extérieur");
        expect(BoardScan.score(0, -104).encoded().equals("T20"), "triple 20");
        expect(BoardScan.score(165, 0).encoded().equals("D6"), "double 6");
        expect(BoardScan.score(0, 80).encoded().equals("3"), "simple 3");
        expect(BoardScan.score(-80, 0).encoded().equals("11"), "simple 11");
        expect(BoardScan.score(0, -172).encoded().equals("M"), "hors cible");

        float[][] board = new float[10][8];
        double[] degrees = {45, 63, 117, 135, 225, 243, 297, 315};
        for (int i = 0; i < 8; i++) {
            board[i][i] = 1;
            double x = Math.sin(Math.toRadians(degrees[i]));
            double y = -Math.cos(Math.toRadians(degrees[i]));
            board[8][i] = (float) (440 + 310 * x / (1 + 0.15 * y));
            board[9][i] = (float) (490 + 280 * y / (1 + 0.15 * y));
        }
        board[8][0] = 10;
        float[][] tips = {{0.95f, 0.8f, 0.9f, 0.3f}, {440, 441, 440, 800}, {490, 491, 303, 400}};
        BoardScan result = BoardScan.detect(board, tips);
        expect(result != null && result.tips.size() == 2, "détection unique des pointes");
        expect(result.hit(result.tips.get(0)).encoded().equals("DB"), "centre avec perspective");
        expect(result.hit(result.tips.get(1)).encoded().equals("T20"), "projection hors axe");
        expect(BoardScan.detect(new float[10][8], tips) == null, "cible absente");
    }

    private static void checkStats() {
        Match game = new Match(Match.Mode.X501, false, List.of("Alice", "Bob"));
        play(game, "180", "60", "140", "42", "100", "90", "120");
        PlayerStats stats = new PlayerStats(game, 0);
        expect(stats.rounds.size() == 4 && stats.average() == 105 && stats.busts == 1, "bust dans la moyenne");
        expect(stats.firstThree == 420 && stats.recent == 240 && stats.bestRound == 1, "évolution par joueur");
        expect(stats.hundreds == 3 && stats.bigScores == 2 && stats.maximums == 1, "seuils des volées");
        expect(new PlayerStats(game, 1).average() == 64, "autre joueur");
        game.undo();
        expect(new PlayerStats(game, 0).busts == 0, "annulation dans les statistiques");
        Match cricket = new Match(Match.Mode.CRICKET, false, List.of("Alice", "Bob"));
        play(cricket, "T20 D20 B");
        PlayerStats marks = new PlayerStats(cricket, 0);
        expect(marks.closed == 1 && marks.marks == 4 && marks.scored == 40, "marques et surplus distincts");
        expect(ScoreInput.fromHits(List.of(new ScoreInput.Hit(12, 1))).encoded().equals("S12"),
                "simple distinct du total après saisie");
    }

    private static void checkCheckout() {
        expect(Checkout.route(32, true).get(0).encoded().equals("D16"), "sortie sur double seize");
        expect(Checkout.route(170, true).get(2).encoded().equals("DB"), "sortie maximale avec double");
        expect(Checkout.route(159, true).isEmpty(), "score sans sortie double en trois lancers");
        expect(Checkout.route(180, false).size() == 3, "sortie directe maximale");
        expect(Checkout.route(12, false).get(0).encoded().equals("12"), "simple en sortie directe");
        expect(Checkout.route(1, true).isEmpty(), "sortie double impossible sur 1");
        for (int score = 1; score <= 180; score++) {
            for (boolean doubleOut : new boolean[] {false, true}) {
                List<ScoreInput.Hit> checkout = Checkout.route(score, doubleOut);
                if (checkout.isEmpty()) continue;
                expect(checkout.size() <= 3 && checkout.stream().mapToInt(ScoreInput.Hit::points).sum() == score,
                        "somme exacte de la sortie " + score);
                expect(!doubleOut || checkout.get(checkout.size() - 1).multiplier() == 2, "dernier double " + score);
            }
        }
        Match forDouble = new Match(Match.Mode.X301, true, Arrays.asList("A", "B"));
        play(forDouble, "180", "180", "89", "0");
        expect(ScoreSpeech.finish(forDouble).contains("A, 32 à faire. Pour finir, double 16."),
                "sortie double annoncée");
    }

    private static void checkSpokenLists() {
        for (String phrase : List.of("Simon a fait double 20 18 et triple 1",
                "Simon a fait double vingt, dix-huit et triple un",
                "Simon a fait double vin, 18 et triplant", "Simon a fait double 2018 et triple 1",
                "Simon a fait double vingt-dix-huites et triplants.")) {
            ScoreInput score = NaturalVoice.score(phrase, false);
            expect(score.encoded().equals("D20 18 T1") && score.total == 61, "volée mixte " + phrase);
            expect(!NaturalVoice.needsSecondPass(phrase, false, 56000, false), "lecture directe " + phrase);
            expect(NaturalVoice.player(phrase).equals("simon"), "joueur annoncé");
            expect(NaturalVoice.score(phrase, true).encoded().equals("D20 18 T1"), "cibles Cricket");
        }
        for (String phrase : List.of("12, 13, 14", "douze treize quatorze", "121314", "12 13 et 14")) {
            ScoreInput score = NaturalVoice.score(phrase, false);
            expect(score.encoded().equals("12 13 14") && score.total == 39, "trois simples " + phrase);
        }
        expect(NaturalVoice.needsSecondPass("D’où es-tu ?", false, 24000, false), "réécoute sans mot-clé");
        expect(NaturalVoice.needsSecondPass("Double vingt", false, 64000, false), "phrase longue tronquée");
        expect(!NaturalVoice.needsSecondPass("Oui", false, 12000, false), "confirmation immédiate");
        expect(NaturalVoice.needsSecondPass("12, 3, 14", false, 30000, true), "nombre incertain");
        expect(!NaturalVoice.needsSecondPass("12, 13, 14", false, 30000, false), "liste claire");
        expect(VoiceInterpretation.prepare("D’où es-tu ?", false) == null, "aucun score inventé");
        VoiceInterpretation.Request rescue = VoiceInterpretation.prepare("D’où es-tu ?", "12 13 14", false);
        expect(rescue.grammar().contains("\"DARTS S12 S13 S14\""), "seconde lecture exploitable");
        VoiceInterpretation.Request mixed = VoiceInterpretation.prepare(
                "Les flèches donnent double vingt, 18 et triple un.", false);
        expect(mixed.grammar().equals("root ::= \"UNKNOWN\" | \"DARTS D20 S18 T1\"\n"),
                "aucune option de score partiel");
        expect(VoiceInterpretation.prepare("Simon a fait double 28 et triple 1", false) == null,
                "pas de triple isolé si la première cible est impossible");
        expect(VoiceInterpretation.prepare("Simon a fait double 20, 18 et triple", false) == null,
                "pas de proposition tronquée");
        expect(VoiceInterpretation.prepare("Simon a fait double 20 18 et triple 1 puis 9", false) == null,
                "quatrième cible refusée");
        expect(VoiceInterpretation.prepare("Pas double 20, 18 et triple 1", false) == null, "négation");
    }

    private static void checkAssistant() {
        VoiceInterpretation.Request score = VoiceInterpretation.prepare(
                "Sur cette volée, ça me donne quatre-vingt-dix points.", false);
        expect(score != null && score.grammar().contains("\"SCORE 90\""),
                "l’IA ne peut choisir que le total entendu");
        expect(VoiceInterpretation.prepare("On a pris trois boissons.", false) == null,
                "les phrases hors jeu ne sollicitent pas le modèle");
        VoiceInterpretation.Request cricket = VoiceInterpretation.prepare(
                "Les flèches ont donné un simple dix-neuf et une bulle.", true);
        expect(cricket != null && cricket.grammar().contains("\"DARTS S19 B\""),
                "les cibles sont conservées dans l’ordre");
        VoiceInterpretation.Request repeated = VoiceInterpretation.prepare(
                "Les deux premières dans le triple vin, la dernière dans le double 16.", false);
        expect(repeated != null && repeated.grammar().contains("\"DARTS T20 T20 D16\""),
                "les corrections de transcription restent disponibles pour l’IA");
        expect(VoiceInterpretation.decode("DARTS T20 T20 T20", false).score().total == 180,
                "une proposition conserve le détail des fléchettes");
        expect(VoiceInterpretation.decode("FIX 41", false).action() == VoiceInterpretation.Action.REPLACE,
                "la correction reste distincte d’une nouvelle volée");
        expect(VoiceInterpretation.decode("SCORE 179", false) == null, "total impossible rejeté");
        expect(VoiceInterpretation.decode("SCORE 60", true) == null, "les cibles sont requises au Cricket");
        expect(VoiceInterpretation.decode("DARTS T21", false) == null, "cible impossible rejetée");
        expect(VoiceInterpretation.decode("DARTS T20 T20 T20 D16", false) == null, "limite de trois fléchettes");
        expect(VoiceInterpretation.decode("UNDO", false) == null, "les actions hors contrat sont rejetées");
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
