package io.github.sygix.flechettes;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

final class ScoreInput {
    record Hit(int number, int multiplier) {
        Hit {
            boolean valid = number == 0 && multiplier == 1
                    || number >= 1 && number <= 20 && multiplier >= 1 && multiplier <= 3
                    || number == 25 && multiplier >= 1 && multiplier <= 2;
            if (!valid) throw new IllegalArgumentException("Cette cible est impossible.");
        }

        int points() {
            return number * multiplier;
        }

        String label() {
            if (number == 0) return "Raté";
            if (number == 25) return multiplier == 2 ? "Double bull" : "Bull";
            return switch (multiplier) {
                case 2 -> "D" + number;
                case 3 -> "T" + number;
                default -> Integer.toString(number);
            };
        }

        String encoded() {
            return switch (label()) {
                case "Raté" -> "M";
                case "Bull" -> "B";
                case "Double bull" -> "DB";
                default -> label();
            };
        }
    }

    private static final String[] SMALL = {
            "zero", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf",
            "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize"
    };
    private static final String[] TENS = {"", "", "vingt", "trente", "quarante", "cinquante", "soixante"};
    private static final Set<String> MULTIPLIERS = words("s", "simple", "d", "double", "t", "triple", "treble");
    private static final Set<String> BULL = words("b", "bull", "bul", "boule", "bulle", "centre");
    private static final Set<String> MISS = words("m", "rate", "ratee", "manque", "manquee", "rien", "miss");
    private static final Map<String, Integer> NUMBERS = numberWords();
    private static final boolean[] POSSIBLE = possibleTotals();

    final int total;
    final List<Hit> hits;

    private ScoreInput(int total, List<Hit> hits) {
        this.total = total;
        this.hits = Collections.unmodifiableList(new ArrayList<>(hits));
    }

    static ScoreInput parse(String raw, boolean cricket) {
        String normalized = normalize(raw);
        if (normalized.isEmpty()) throw new IllegalArgumentException("Saisis le score de la volée.");
        if (!cricket) {
            String totalText = normalized.replaceFirst("^(?:j ai (?:marque|fait)|score(?: de)?|total(?: de)?) ", "")
                    .replaceFirst(" points?$", "");
            Integer total = integer(totalText);
            if (total != null) {
                if (total >= 0 && total < POSSIBLE.length && POSSIBLE[total]) {
                    return new ScoreInput(total, Collections.emptyList());
                }
                throw new IllegalArgumentException("Ce total est impossible en trois fléchettes.");
            }
        }

        String[] tokens = normalized.replaceAll("(?:^| )(?:puis|et ensuite|ensuite|points?|flechettes?)(?= |$)", " ")
                .trim().split(" +");
        List<Hit> hits = new ArrayList<>();
        int index = 0;
        while (index < tokens.length) {
            if (!hits.isEmpty() && tokens[index].equals("et") && index + 1 < tokens.length) index++;
            if (hits.size() == 3) throw new IllegalArgumentException("Une volée contient jusqu’à trois fléchettes.");
            int multiplier = 1;
            String token = tokens[index];
            if (MULTIPLIERS.contains(token)) {
                multiplier = switch (token.charAt(0)) {
                    case 'd' -> 2;
                    case 't' -> 3;
                    default -> 1;
                };
                index++;
                if (index == tokens.length) throw format(cricket);
                token = tokens[index];
            }

            if (token.matches("[sdt][0-9]{1,2}") && multiplier == 1) {
                int factor = token.startsWith("t") ? 3 : token.startsWith("d") ? 2 : 1;
                hits.add(new Hit(Integer.parseInt(token.substring(1)), factor));
                index++;
                continue;
            }

            if (token.equals("db") || token.equals("bullseye") ||
                    token.equals("bull") && index + 1 < tokens.length && tokens[index + 1].equals("seye")) {
                if (multiplier == 3) throw format(cricket);
                if (token.equals("bull")) index++;
                hits.add(new Hit(25, 2));
                index++;
                continue;
            }

            if (BULL.contains(token)) {
                hits.add(new Hit(25, multiplier));
                index++;
                continue;
            }

            if (MISS.contains(token)) {
                hits.add(new Hit(0, multiplier));
                index++;
                continue;
            }

            Integer number = null;
            int end = Math.min(tokens.length, index + 5);
            for (; end > index; end--) {
                number = integer(String.join(" ", Arrays.copyOfRange(tokens, index, end)));
                if (number != null) break;
            }
            if (number == null) throw format(cricket);
            if (number == 50 && multiplier == 1) hits.add(new Hit(25, 2));
            else hits.add(new Hit(number, multiplier));
            index = end;
        }
        return fromHits(hits);
    }

    static ScoreInput fromHits(List<Hit> hits) {
        if (hits.isEmpty() || hits.size() > 3) {
            throw new IllegalArgumentException("Indique une à trois fléchettes.");
        }
        return new ScoreInput(hits.stream().mapToInt(Hit::points).sum(), hits);
    }

    String encoded() {
        if (hits.isEmpty()) return Integer.toString(total);
        StringJoiner joined = new StringJoiner(" ");
        for (Hit hit : hits) joined.add(hit.encoded());
        // Keep a lone single distinct from an X01 total, including the final dart.
        return hits.size() == 1 && joined.toString().matches("[0-9]+")
                ? "S" + joined : joined.toString();
    }

    String label() {
        if (hits.isEmpty()) return Integer.toString(total);
        StringJoiner joined = new StringJoiner(" · ");
        for (Hit hit : hits) joined.add(hit.label());
        return joined.toString();
    }

    private static IllegalArgumentException format(boolean cricket) {
        return new IllegalArgumentException(cricket
                ? "Indique les cibles, par exemple « triple vingt, double seize, bull »."
                : "Indique un total ou des cibles, par exemple « soixante » ou « T20 D16 ».");
    }

    static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    static Integer integer(String text) {
        if (text.matches("[0-9]{1,3}")) return Integer.valueOf(text);
        return NUMBERS.get(text);
    }

    private static Set<String> words(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private static Map<String, Integer> numberWords() {
        Map<String, Integer> words = new HashMap<>();
        words.put("une", 1);
        for (int value = 0; value <= 180; value++) {
            words.put(french(value), value);
            words.put(french(value).replace(" et ", " "), value);
        }
        for (int unit = 0; unit <= 9; unit++) {
            String suffix = unit == 0 ? "" : " " + SMALL[unit];
            String alternate = unit == 1 ? " et un" : suffix;
            words.put("septante" + suffix, 70 + unit);
            words.put("huitante" + suffix, 80 + unit);
            words.put("octante" + suffix, 80 + unit);
            words.put("nonante" + suffix, 90 + unit);
            words.put("septante" + alternate, 70 + unit);
            words.put("huitante" + alternate, 80 + unit);
            words.put("nonante" + alternate, 90 + unit);
        }
        words.put("quatre vingt", 80);
        words.put("cent quatre vingt", 180);
        return words;
    }

    private static String french(int n) {
        if (n < SMALL.length) return SMALL[n];
        if (n < 20) return "dix " + SMALL[n - 10];
        if (n < 70) {
            int unit = n % 10;
            return TENS[n / 10] + (unit == 0 ? "" : (unit == 1 ? " et " : " ") + SMALL[unit]);
        }
        if (n < 80) return "soixante" + (n == 71 ? " et " : " ") + french(n - 60);
        if (n < 100) return n == 80 ? "quatre vingts" : "quatre vingt " + french(n - 80);
        return n == 100 ? "cent" : "cent " + french(n - 100);
    }

    private static boolean[] possibleTotals() {
        List<Integer> dartPoints = new ArrayList<>(Arrays.asList(0, 25, 50));
        for (int i = 1; i <= 20; i++) {
            for (int multiplier = 1; multiplier <= 3; multiplier++) dartPoints.add(i * multiplier);
        }
        boolean[] totals = new boolean[181];
        for (int first : dartPoints) {
            for (int second : dartPoints) {
                for (int third : dartPoints) totals[first + second + third] = true;
            }
        }
        return totals;
    }
}
