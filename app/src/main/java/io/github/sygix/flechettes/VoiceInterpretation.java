package io.github.sygix.flechettes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class VoiceInterpretation {
    enum Action { SCORE, REPLACE, TABLE, FINISH }

    record Proposal(Action action, ScoreInput score) {}
    record Request(String prompt, String grammar) {}
    private record DartMention(int position, String target) {}

    private static final String TARGET = "([1-9]|1[0-9]|20)(?![0-9])";
    private static final Pattern QUALIFIED = Pattern.compile("\\b(simple|double|triple)s? (?:en |sur |le )?" + TARGET);
    private static final Pattern SINGLE = Pattern.compile("\\b(\\d+)\\b(?! ?(?:fois|x|premier\\w*|dernier\\w*|flechettes?|simples|doubles|triples|bulls|bulles)\\b)");
    private static final Pattern POST_QUALIFIED = Pattern.compile("\\b" + TARGET + " (simple|double|triple)\\b(?! \\d)");
    private static final Pattern BULL = Pattern.compile("\\b(double )?(?:bull|bulle|centre)\\b");
    private static final Pattern MISS = Pattern.compile("\\b(?:rate|ratee|manque|manquee|dehors|miss)\\b");
    private static final Pattern REPETITION = Pattern.compile("\\b[23] ?(?:x|fois|premier\\w*|dernier\\w*|flechettes?"
            + "|simples|doubles|triples|bulls|bulles)\\b");
    private static final Pattern QUERY = Pattern.compile("^(?:peu[tx] tu|tu peux|pourrais tu|tu pourrais|dis moi"
            + "|est ce que|ou|quel|quels|quelle|quelles|combien|comment|c est quoi)\\b");
    private static final Pattern TOTAL = Pattern.compile("\\b(?:volee|points?|marque|total|compte|note|ajoute|mets|score|passage)\\b");
    private static final Pattern TABLE = Pattern.compile("\\b(?:scores?|classement|joueurs?|points?|mene|en sont|en est|en sommes)\\b");
    private static final Pattern FINISH = Pattern.compile("\\b(?:finir|terminer|gagner|vise|viser|sortie|checkout|restants?|reste|fermer)\\b");
    private static final Pattern PREVIOUS = Pattern.compile("\\b(?:precedent|precedente|dernier score|derniere volee"
            + "|volee d avant|trompe|rectification|correction)\\b");

    private static final String SYSTEM = """
            You map French speech during a darts game to one command. Output only the command.
            SCORE number: a total thrown this turn. FIX number: change the previous turn's total.
            DARTS targets: the individual darts thrown in order. FIXDARTS targets: change previous darts.
            Keep repeats. S is single, D is double, T is triple, B is bull, DB is double bull, M is miss.
            TABLE: read scores or standings. FINISH: tell the player how to finish. UNKNOWN: anything else.
            Use the exact numbers or dart targets in the speech. Do not invent points.
            """;

    private VoiceInterpretation() {}

    static Request prepare(String transcript, boolean cricket) {
        return prepare(transcript, "", cricket);
    }

    static Request prepare(String first, String second, boolean cricket) {
        Set<String> choices = new LinkedHashSet<>();
        choices.add("UNKNOWN");
        String primary = candidates(first, cricket, choices);
        String alternate = candidates(second, cricket, choices);
        if (choices.size() == 1) return null;
        StringJoiner options = new StringJoiner(" | ");
        for (String choice : choices) options.add("\"" + choice + "\"");
        String words = primary;
        if (!alternate.isEmpty() && !alternate.equals(primary)) {
            words = primary.isEmpty() ? alternate : "deux transcriptions de la meme volee : " + primary + " / " + alternate;
        }
        return new Request(prompt(words), "root ::= " + options + "\n");
    }

    private static String candidates(String transcript, boolean cricket, Set<String> choices) {
        if (transcript.isEmpty() || transcript.length() > 320) return "";
        String text = cricket ? transcript : NaturalVoice.joinFrenchNumbers(transcript);
        String words = NaturalVoice.normalizeTargetWords(ScoreInput.normalize(text));
        Set<Integer> numbers = new LinkedHashSet<>();
        String canonical = withDigits(words, numbers);
        boolean question = transcript.indexOf('?') >= 0 || QUERY.matcher(words).find();
        boolean finish = question && FINISH.matcher(words).find();
        boolean table = question && TABLE.matcher(words).find();
        if (table) choices.add("TABLE");
        if (finish) choices.add("FINISH");
        if (finish || table || words.matches(".*\\b(?:pas|jamais|moins|reste|restent)\\b.*")) return canonical;

        boolean previous = NaturalVoice.correctsPrevious(transcript) || PREVIOUS.matcher(words).find();
        String total = previous ? "FIX " : "SCORE ";
        String darts = previous ? "FIXDARTS " : "DARTS ";
        ScoreInput exact = NaturalVoice.tryScore(transcript, cricket);
        if (exact != null) {
            if (exact.hits.isEmpty()) choices.add(total + exact.total);
            else {
                StringJoiner hits = new StringJoiner(" ");
                for (ScoreInput.Hit hit : exact.hits) {
                    hits.add(hit.number() >= 1 && hit.number() <= 20 && hit.multiplier() == 1
                            ? "S" + hit.number() : hit.encoded());
                }
                choices.add(darts + hits);
            }
        } else if (canonical.matches(".*\\b(?:simple|double|triple|bull|bulle|centre|ratee?|manquee?|dehors|miss)\\b.*")
                || canonical.matches(".*\\b[0-9]+ (?:et )?[0-9]+ (?:et )?[0-9]+\\b.*")) {
            for (String list : dartSpelling(canonical)) choices.add(darts + list);
        } else if (!cricket && numbers.size() == 1 && TOTAL.matcher(words).find()) {
            int number = numbers.iterator().next();
            if (NaturalVoice.tryScore(Integer.toString(number), false) != null) choices.add(total + number);
        }
        return canonical;
    }

    private static String prompt(String transcript) {
        return "<|im_start|>system\n" + SYSTEM
                + "<|im_end|>\n<|im_start|>user\nmes 2 premieres sont dans le triple 20 et la derniere au double 16"
                + "<|im_end|>\n<|im_start|>assistant\nDARTS T20 T20 D16<|im_end|>\n"
                + "<|im_start|>user\nsur ma derniere volee c etait 42 points"
                + "<|im_end|>\n<|im_start|>assistant\nFIX 42<|im_end|>\n"
                + "<|im_start|>user\nca donne un total de 64 pour mon tour"
                + "<|im_end|>\n<|im_start|>assistant\nSCORE 64<|im_end|>\n"
                + "<|im_start|>user\nsur quoi je lance pour gagner maintenant"
                + "<|im_end|>\n<|im_start|>assistant\nFINISH<|im_end|>\n"
                + "<|im_start|>user\nrappelle moi les scores de toute la partie"
                + "<|im_end|>\n<|im_start|>assistant\nTABLE<|im_end|>\n"
                + "<|im_start|>user\n" + transcript + "<|im_end|>\n<|im_start|>assistant\n";
    }

    private static String withDigits(String text, Set<Integer> numbers) {
        String[] words = text.split(" ");
        StringJoiner normalized = new StringJoiner(" ");
        for (int i = 0; i < words.length;) {
            Integer number = null;
            int end = Math.min(words.length, i + 6);
            for (; end > i; end--) {
                String candidate = String.join(" ", Arrays.copyOfRange(words, i, end));
                if ((candidate.equals("un") || candidate.equals("une"))
                        && (i == 0 || !words[i - 1].matches("simple|double|triple"))) break;
                number = ScoreInput.integer(candidate);
                if (number != null) break;
            }
            if (number == null) {
                normalized.add(words[i++]);
            } else {
                numbers.add(number);
                normalized.add(Integer.toString(number));
                i = end;
            }
        }
        return normalized.toString();
    }

    private static List<String> dartSpelling(String words) {
        List<DartMention> mentions = new ArrayList<>();
        Set<Integer> qualifiedPositions = new LinkedHashSet<>();
        Matcher matcher = QUALIFIED.matcher(words);
        while (matcher.find()) {
            mentions.add(new DartMention(matcher.start(2), encodedDart(matcher.group(1), matcher.group(2))));
            qualifiedPositions.add(matcher.start(2));
        }
        matcher = POST_QUALIFIED.matcher(words);
        while (matcher.find()) {
            if (!qualifiedPositions.contains(matcher.start(1))) {
                mentions.add(new DartMention(matcher.start(1), encodedDart(matcher.group(2), matcher.group(1))));
                qualifiedPositions.add(matcher.start(1));
            }
        }
        // A missing target must never turn a longer utterance into a partial score.
        if (words.matches(".*\\b(?:simple|double|triple)\\b(?: (?:et|puis))?$")
                && !POST_QUALIFIED.matcher(words).find()) return List.of();
        matcher = SINGLE.matcher(words);
        while (matcher.find()) {
            if (qualifiedPositions.contains(matcher.start())) continue;
            String value = matcher.group();
            if (!value.matches("[1-9]|1[0-9]|20|25|50|0")) return List.of();
            String hit = switch (value) {
                case "0" -> "M";
                case "25" -> "B";
                case "50" -> "DB";
                default -> "S" + value;
            };
            mentions.add(new DartMention(matcher.start(), hit));
        }
        matcher = BULL.matcher(words);
        while (matcher.find()) mentions.add(new DartMention(matcher.start(), matcher.group(1) == null ? "B" : "DB"));
        matcher = MISS.matcher(words);
        while (matcher.find()) mentions.add(new DartMention(matcher.start(), "M"));

        List<String> alternatives = new ArrayList<>();
        if (mentions.isEmpty() || mentions.size() > 3) return alternatives;
        mentions.sort(Comparator.comparingInt(DartMention::position));
        String[] darts = mentions.stream().map(DartMention::target).toArray(String[]::new);
        alternatives.add(String.join(" ", darts));
        if (REPETITION.matcher(words).find()) {
            if (darts.length == 1) {
                alternatives.add(darts[0] + " " + darts[0]);
                alternatives.add(darts[0] + " " + darts[0] + " " + darts[0]);
            } else if (darts.length == 2) {
                alternatives.add(darts[0] + " " + darts[0] + " " + darts[1]);
                alternatives.add(darts[0] + " " + darts[1] + " " + darts[1]);
            }
        }
        return alternatives;
    }

    private static String encodedDart(String multiplier, String target) {
        return Character.toUpperCase(multiplier.charAt(0)) + target;
    }

    static Proposal decode(String response, boolean cricket) {
        if (response == null) return null;
        String line = response.trim();
        if ("TABLE".equals(line)) return new Proposal(Action.TABLE, null);
        if ("FINISH".equals(line)) return new Proposal(Action.FINISH, null);
        int space = line.indexOf(' ');
        if (space < 0 || line.length() > 48) return null;
        String operation = line.substring(0, space);
        String payload = line.substring(space + 1);
        boolean total = operation.equals("SCORE") || operation.equals("FIX");
        boolean darts = operation.equals("DARTS") || operation.equals("FIXDARTS");
        if ((!total && !darts) || (total && (cricket || !payload.matches("[0-9]{1,3}")))
                || (darts && !payload.matches("(?:[SDT](?:[1-9]|1[0-9]|20)|DB|B|M)"
                        + "(?: (?:[SDT](?:[1-9]|1[0-9]|20)|DB|B|M)){0,2}"))) return null;
        try {
            ScoreInput score = ScoreInput.parse(payload, cricket);
            boolean correction = operation.startsWith("FIX");
            return new Proposal(correction ? Action.REPLACE : Action.SCORE, score);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
