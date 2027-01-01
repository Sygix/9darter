package io.github.sygix.flechettes;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NaturalVoice {
    private static final String FILLER = "^(?:(?:euh|heu|alors|allez|bon|ok|d accord|bien|eh bien|du coup|donc) )+";
    private static final String COURTESY = " (?:s il te plait|s il vous plait|merci)$";
    private static final Pattern PLAYER = Pattern.compile(
            "^(?:pour )?([a-z0-9]+(?: [a-z0-9]+){0,3}) a (?:fai[st]|marque|mis|touche|obtenu) ");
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

    private static final String GENERAL_HINT =
            "Nous jouons aux fléchettes. Volée, cricket, bull, double bull, simple, double et triple.";

    static String hint(String players, int samples, boolean quick) {
        if (!quick) {
            // Spelled-out numbers give the second decoder a different way to
            // separate targets that were fused into a single digit sequence.
            return "Partie de fléchettes avec " + players + ". Un, deux, trois, quatre, cinq, six, sept, huit, "
                    + "neuf, dix, onze, douze, treize, quatorze, quinze, seize, dix-sept, dix-huit, dix-neuf, vingt.";
        }
        if (samples < SpeechSegmenter.SAMPLE_RATE * 5 / 2) return GENERAL_HINT;
        return "Fléchettes avec " + players + ". Score de la volée en chiffres. "
                + "Simple, double, triple, bull, raté. Triple 1, double 2, simple 3.";
    }

    static boolean needsSecondPass(String text, boolean cricket, int samples, boolean uncertainNumber) {
        if (command(text) != VoiceCommand.NONE) return false;
        ScoreInput score = tryScore(text, cricket);
        if (score == null) return true;
        if (uncertainNumber && score.hits.stream().allMatch(hit -> hit.multiplier() == 1)) return true;
        // A single target from a long recording may be a clipped list.
        return score.hits.size() == 1 && samples >= 3 * SpeechSegmenter.SAMPLE_RATE;
    }

    static String player(String transcript) {
        Matcher named = PLAYER.matcher(CORRECTION.matcher(tidy(transcript)).replaceFirst(""));
        return named.find() ? named.group(1) : null;
    }

    static ScoreInput tryScore(String transcript, boolean cricket) {
        try {
            return score(transcript, cricket);
        } catch (IllegalArgumentException unclear) {
            return null;
        }
    }

    static ScoreInput score(String transcript, boolean cricket) {
        String text = transcript.replace("×", " x ");
        String words = CORRECTION.matcher(tidy(cricket ? text : joinFrenchNumbers(text))).replaceFirst("")
                .replaceFirst("^pour moi ", "")
                .trim();
        words = PLAYER.matcher(words).replaceFirst("");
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
        return words.replaceAll("\\b(simple|double|triple)s? (?:vin|vain)\\b", "$1 vingt")
                .replaceAll("\\bdix huites?\\b", "dix huit")
                .replaceAll("\\b(1[0-9]|20)(1[0-9]|20)(1[0-9]|20)\\b", "$1 $2 $3")
                .replaceAll("\\b(simple|double|triple)(?: en| un)($| (?=et |puis |ensuite ))", "$1 1$2")
                .replaceAll("\\b(tripl|doubl)ants?\\b", "$1e 1")
                .replaceAll("\\b(simple|double|triple) (20|1[0-9])(1[0-9]|20)\\b", "$1 $2 $3")
                .replaceAll("\\b([1-9]|1[0-9]|20) (?:et puis|et aussi) ", "$1 puis ")
                .replaceAll("\\btreze\\b", "treize")
                .replaceAll("\\bd ouze\\b", "douze")
                .replaceAll("\\btrei\\b", "treize")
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
