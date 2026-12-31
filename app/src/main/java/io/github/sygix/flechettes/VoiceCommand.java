package io.github.sygix.flechettes;

enum VoiceCommand {
    CONFIRM, CORRECT, UNDO, SCORES, FINISH, REPEAT, STOP, NONE;

    static VoiceCommand parse(String text) {
        String words = ScoreInput.normalize(text)
                .replaceFirst("^(?:s il te plait|s il vous plait) ", "")
                .replaceFirst(" (?:s il te plait|s il vous plait)$", "");
        return switch (words) {
            case "valide", "valider", "je valide", "oui", "oui valide", "c est bon",
                    "valide le score", "valide la volee", "je valide la volee",
                    "confirme", "confirmer", "je confirme", "confirme le score", "confirmer le score",
                    "enregistre", "enregistrer" -> CONFIRM;
            case "non", "corrige", "corriger", "je corrige", "recommence", "recommencer",
                    "annule la saisie", "annuler la saisie" -> CORRECT;
            case "repete", "repeter", "redis", "redis le score", "repete le score",
                    "repete la volee" -> REPEAT;
            case "stop", "pause", "arrete", "arreter", "stop la dictee",
                    "arrete la dictee", "arrete le micro", "coupe le micro" -> STOP;
            default -> isScoreRequest(words) ? SCORES : NONE;
        };
    }

    private static boolean isScoreRequest(String words) {
        return words.matches("(?:(?:annonce|annoncer|lis|lire|donne|dis|quel est|quels sont)(?: moi)? "
                + "|(?:peux tu|tu peux) (?:m annoncer|me lire|me donner|me dire) )?"
                + "(?:(?:le|les) )?(?:scores?|tableau(?: des scores)?|classement)");
    }
}
