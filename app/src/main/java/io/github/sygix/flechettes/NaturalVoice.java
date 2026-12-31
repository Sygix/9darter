package io.github.sygix.flechettes;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NaturalVoice {
    private static final String FILLER = "^(?:(?:euh|heu|alors|allez|bon|ok|d accord|bien|eh bien|du coup|donc) )+";
    private static final String COURTESY = " (?:s il te plait|s il vous plait|merci)$";
    private static final String SCORE_PREFIX = "^(?:j ai (?:(?:fait|marque|mis|touche|compte|obtenu|dit) |fini (?:sur|avec) )?"
            + "|j en ai (?:fait|marque|mis) |(?:ca|cela) (?:me )?(?:fait|donne) |"
            + "ma volee (?:fait|vaut) |(?:j annonce|je marque) |(?:note|enregistre|ajoute)(?: moi)? "
            + "|(?:tu peux|peux tu) (?:me )?(?:noter|enregistrer|ajouter) "
            + "|(?:le )?(?:score|total)(?: de la volee)?(?: est de)? )";
    private static final String SCORE_SUFFIX = "(?: (?:pour moi|cette fois|en tout|au total"
            + "|(?:pour|sur) (?:cette|la) volee|sur (?:ce|le) tour"
            + "|(?:tu peux|peux tu) (?:le |la |me |l )?(?:noter|enregistrer|valider)"
            + "(?: ca| la volee| le score)?))+$";
    private static final Pattern REPEATED_TARGET = Pattern.compile(
            "(?<![a-z0-9])(?<count>une|un|deux|trois|1|2|3) fois (?:le |la |un |une )?"
                    + "(?<target>15|16|17|18|19|20|vingt|dix neuf|dix huit|dix sept|seize|quinze|bull|bulle)"
                    + "(?![a-z0-9])");
    private static final Pattern SPLIT_FRENCH_NUMBER = Pattern.compile(
            "(?<![\\p{L}0-9])(60|70|80|90) *[-–] *([1-9]|1[0-9])(?![0-9])");

    private NaturalVoice() {}

    static VoiceCommand command(String transcript) {
        String words = tidy(transcript);
        VoiceCommand known = VoiceCommand.parse(words);
        if (known != VoiceCommand.NONE) return known;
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

    static ScoreInput score(String transcript, boolean cricket) {
        String words = tidy(cricket ? transcript : joinFrenchNumbers(transcript))
                .replaceFirst("^(?:(?:non|attends|en fait|plutot|rectification|pardon|petite correction) )+", "")
                .replaceFirst("^(?:c etait pas ca|ce n etait pas ca|je me suis trompe|je me suis trompee) ", "")
                .replaceFirst("^c etait ", "")
                .replaceFirst("^pour moi ", "")
                .replaceFirst(SCORE_PREFIX, "")
                .replaceFirst("^(?:un )?total de ", "")
                .replaceFirst(SCORE_SUFFIX, "")
                .trim();
        if (words.matches(".*(?:^| )(?:pas|jamais|moins|reste|restent)(?: |$).*")) {
            throw new IllegalArgumentException("Quel score veux-tu compter pour cette volée ?");
        }
        words = words
                .replaceAll("\\b(?:un|une|le|la) (?=(?:simple|double|triple|bull|bulle)\\b)", "")
                .replaceAll("\\b(?:puis|puy|et)(?: en)? (?=(?:simple|double|triple|bull|bulle)\\b)", "")
                .replaceAll("\\b(?:j ai |j en ai )?(?:ratee?|manquee?) (?:la derniere|la troisieme|"
                        + "une flechette|mon dernier lancer)\\b", "rate")
                .replaceAll("\\b(?:j en ai |j ai )(?=(?:rate|manque)\\b)", "")
                .trim();
        Matcher targets = REPEATED_TARGET.matcher(words);
        StringBuffer expanded = new StringBuffer();
        while (targets.find()) targets.appendReplacement(expanded, repeatTarget(targets));
        targets.appendTail(expanded);
        return ScoreInput.parse(expanded.toString(), cricket);
    }

    private static String tidy(String transcript) {
        return ScoreInput.normalize(transcript).replaceFirst(FILLER, "").replaceFirst(COURTESY, "");
    }

    private static String joinFrenchNumbers(String transcript) {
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

    private static String repeatTarget(Matcher match) {
        int count = switch (match.group(1)) {
            case "deux", "2" -> 2;
            case "trois", "3" -> 3;
            default -> 1;
        };
        String target = " " + match.group(2);
        StringBuilder darts = new StringBuilder(match.group(2));
        for (int i = 1; i < count; i++) darts.append(target);
        return darts.toString();
    }
}
