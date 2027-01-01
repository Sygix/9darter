package io.github.sygix.flechettes;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NaturalVoice {
    private static final String FILLER = "^(?:(?:euh|heu|alors|allez|bon|ok|d accord|bien|eh bien|du coup|donc) )+";
    private static final String COURTESY = " (?:s il te plait|s il vous plait|merci)$";
    private static final Pattern SCORE_PREFIX = Pattern.compile(
            "^(?:j ai (?:(?:fai[st]|marque|mis|touche|compte|obtenu|dit) |fini (?:sur|avec) )?"
            + "|j en ai (?:fai[st]|marque|mis) |(?:ca|cela) (?:me )?(?:fait|donne) |"
            + "ma volee (?:fait|vaut) |(?:j annonce|je marque) |(?:note|enregistre|ajoute)(?: moi)? "
            + "|(?:tu peux|peux tu) (?:me )?(?:noter|enregistrer|ajouter) "
            + "|(?:le )?(?:score|total)(?: de la volee)?(?: est de)? )");
    private static final String SCORE_SUFFIX = "(?: (?:pour moi|cette fois|en tout|au total"
            + "|(?:pour|sur) (?:cette|la) volee|sur (?:ce|le) tour"
            + "|(?:tu peux|peux tu) (?:le |la |me |l )?(?:noter|enregistrer|valider)"
            + "(?: ca| la volee| le score)?))+$";
    private static final String COUNT = "(\\d+|une?|deux|trois|quatre|cinq|six|sept|huit|neuf|dix)";
    private static final String NUMBER = "(?:\\d{1,2}|dix sept|dix huit|dix neuf|vingt cinq|vingt|"
            + "une?|deux|trois|quatre|cinq|six|sept|huit|neuf|dix|onze|douze|treize|quatorze|quinze|seize)";
    private static final String TARGET = "(?:[sdt]\\d{1,2}|(?:simple|double|triple)s? ?" + NUMBER
            + "|(?:double )?bulles?|(?:double )?bull|" + NUMBER + ")";
    private static final Pattern TIMES_FIRST = Pattern.compile(
            "(?<![a-z0-9])" + COUNT + " ?(?:fois|x) ?(?:le |la |un |une |de |du )?(" + TARGET + ")(?![a-z0-9])");
    private static final Pattern TIMES_LAST = Pattern.compile(
            "(?<![a-z0-9])(" + TARGET + ") " + COUNT + " ?(?:fois|x)(?![a-z0-9])");
    private static final Pattern PLURAL_TARGET = Pattern.compile(
            "(?<![a-z0-9])" + COUNT + " ((?:simples|doubles|triples) " + NUMBER + "|bulls|bulles)(?![a-z0-9])");
    private static final Pattern CORRECTION = Pattern.compile("^(?:(?:non|attends|en fait|plutot|rectification"
            + "|pardon|petite correction|c etait pas ca|ce n etait pas ca|c etait|je me suis trompee?"
            + "|(?:(?:tu peux|peux tu) )?(?:remplace|remplacer|corrige|corriger) "
            + "(?:la derniere volee|le dernier score|mon dernier score) (?:par|en)) )+");
    private static final Pattern SPLIT_FRENCH_NUMBER = Pattern.compile(
            "(?<![\\p{L}0-9])(60|70|80|90) *[-–] *([1-9]|1[0-9])(?![0-9])");

    private NaturalVoice() {}

    static VoiceCommand command(String transcript) {
        String words = tidy(transcript);
        VoiceCommand known = VoiceCommand.parse(words);
        if (known != VoiceCommand.NONE) return known;
        if (words.matches("(?:(?:tu peux|peux tu) )?(?:annule|annuler|retire|retirer|enleve|enlever) "
                + "(?:la derniere volee|le dernier score|mon dernier score|ce score|ce dernier score)")) {
            return VoiceCommand.UNDO;
        }
        if (words.matches("(?:(?:dis moi|tu peux me dire|peux tu me dire) )?(?:(?:combien"
                + "(?: il (?:faut|reste)| je dois)?(?: faire)?|qu est ce que je dois faire) "
                + "pour finir(?: la partie)?|comment (?:je peux )?finir|(?:quelle est )?la finition"
                + "|(?:quel est )?le checkout|qu est ce qu il reste a faire)")) return VoiceCommand.FINISH;
        if (words.matches("on en est (?:ou|tout|t ou)|ou (?:en est on|on en est|est ce qu on en est)"
                + "|(?:dis moi |tu peux me dire |peux tu me dire )?(?:combien (?:il )?reste(?: a .+)?"
                + "|qui mene|quel est le classement)"
                + "|(?:(?:tu peux|peux tu|est ce que tu peux) (?:me |m )?)?"
                + "(?:annoncer|lire|donner|dire|rappeler|montre(?: moi)?) "
                + "(?:le score|les scores|le tableau(?: des scores)?|le classement)")) {
            return VoiceCommand.SCORES;
        }
        if (words.matches("(?:(?:oui|exact|parfait)(?: |$))*(?:c est (?:ca|bien ca|exactement ca|correct|bon)"
                + "|(?:tu peux|peux tu) (?:(?:le|la|l) )?(?:valider|noter|enregistrer)"
                + "(?: ca| le score| la volee)?|(?:note|enregistre|valide)(?: ca| le score| la volee))"
                + "|exact|exactement|parfait|oui oui|oui je (?:valide|confirme)")) {
            return VoiceCommand.CONFIRM;
        }
        if (words.matches("(?:(?:non|attends) )?(?:je (?:me suis trompe|veux corriger|recommence)"
                + "|ce n est pas (?:ca|bon)|c est pas (?:ca|bon)|il faut corriger|on recommence|corrige)")) {
            return VoiceCommand.CORRECT;
        }
        if (words.matches("(?:tu peux |peux tu )?(?:arreter d ecouter|arreter le micro|mettre en pause"
                + "|arreter la dictee)|(?:(?:on|en) fait )?une pause|coupe la dictee")) return VoiceCommand.STOP;
        if (words.matches("(?:tu peux |peux tu )?(?:me )?(?:repeter|redire)(?: le score| la volee| ca)?")) {
            return VoiceCommand.REPEAT;
        }
        return VoiceCommand.NONE;
    }

    static boolean correctsPrevious(String transcript) {
        Matcher correction = CORRECTION.matcher(tidy(transcript));
        return correction.find() && !correction.group().matches("(?:(?:attends|pardon) )+");
    }

    static boolean retryWithMoreContext(String transcript, boolean cricket) {
        if (transcript.isEmpty()) return true;
        if (command(transcript) != VoiceCommand.NONE) return false;
        try {
            score(transcript, cricket);
            return false;
        } catch (IllegalArgumentException unclear) {
            String words = tidy(transcript);
            return SCORE_PREFIX.matcher(words).find() || correctsPrevious(transcript)
                    || words.matches(".*\\b(?:[0-9]+|double|triple|bull|bulle|score|volee|marque|finir)\\b.*");
        }
    }

    static ScoreInput score(String transcript, boolean cricket) {
        String text = transcript.replace("×", " x ");
        String words = CORRECTION.matcher(tidy(cricket ? text : joinFrenchNumbers(text))).replaceFirst("")
                .replaceFirst("^pour moi ", "")
                .trim();
        words = SCORE_PREFIX.matcher(words).replaceFirst("")
                .replaceFirst("^(?:un )?total de ", "")
                .replaceFirst(SCORE_SUFFIX, "")
                .trim();
        if (words.matches(".*(?:^| )(?:pas|jamais|moins|reste|restent)(?: |$).*")) {
            throw new IllegalArgumentException("Quel score veux-tu compter pour cette volée ?");
        }
        words = normalizeTargetWords(words)
                .replaceAll("\\b(?:un|une|le|la) (?=(?:simple|double|triple|bull|bulle)\\b)", "")
                .replaceAll("\\b(?:puis|puy|et)(?: en)? (?=(?:simple|double|triple|bull|bulle)\\b)", "")
                .replaceAll("\\b(?:j ai |j en ai )?(?:ratee?|manquee?) (?:la derniere|la troisieme|"
                        + "une flechette|mon dernier lancer)\\b", "rate")
                .replaceAll("\\b(?:j en ai |j ai )(?=(?:rate|manque)\\b)", "")
                .trim();
        words = expandRepetitions(words, TIMES_FIRST, 1, 2);
        words = expandRepetitions(words, TIMES_LAST, 2, 1);
        words = expandRepetitions(words, PLURAL_TARGET, 1, 2);
        return ScoreInput.parse(words, cricket);
    }

    private static String tidy(String transcript) {
        return ScoreInput.normalize(transcript).replaceAll("\\benfait\\b", "en fait")
                .replaceFirst(FILLER, "").replaceFirst(COURTESY, "");
    }

    static String normalizeTargetWords(String words) {
        return words.replaceAll("\\b(simple|double|triple)s? vin\\b", "$1 vingt")
                // In a qualified target, 21–23 are invalid. Whisper can join
                // « vingt trois fois » into « 23 fois ».
                .replaceAll("\\b(simple|double|triple)s? 2([123]) fois\\b", "$1 20 $2 fois");
    }

    static String joinFrenchNumbers(String transcript) {
        Matcher pieces = SPLIT_FRENCH_NUMBER.matcher(transcript);
        StringBuffer joined = new StringBuffer();
        while (pieces.find()) {
            int tens = Integer.parseInt(pieces.group(1));
            int end = Integer.parseInt(pieces.group(2));
            // A transcription such as 70-18 has represented « dix » in both tokens.
            if (tens % 20 == 10 && end >= 10) tens -= 10;
            pieces.appendReplacement(joined, Integer.toString(tens + end));
        }
        pieces.appendTail(joined);
        return joined.toString();
    }

    private static String expandRepetitions(String words, Pattern pattern, int countGroup, int targetGroup) {
        Matcher matches = pattern.matcher(words);
        StringBuffer expanded = new StringBuffer();
        while (matches.find()) {
            int count = switch (matches.group(countGroup)) {
                case "un", "une", "1" -> 1;
                case "deux", "2" -> 2;
                case "trois", "3" -> 3;
                default -> throw new IllegalArgumentException("Une volée contient jusqu’à trois fléchettes.");
            };
            String target = matches.group(targetGroup)
                    .replaceFirst("^(simple|double|triple)s? ?", "$1 ")
                    .replaceFirst("^(bull|bulle)s$", "$1");
            StringBuilder darts = new StringBuilder(target);
            for (int i = 1; i < count; i++) darts.append(" puis ").append(target);
            matches.appendReplacement(expanded, Matcher.quoteReplacement(darts.toString()));
        }
        matches.appendTail(expanded);
        return expanded.toString();
    }
}
