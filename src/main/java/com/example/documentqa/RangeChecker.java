package com.example.documentqa;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compares a euro amount in the question with the ranges written in the policy
 * paragraphs ("under €1,000", "€50 or less") in Java instead of in the model.
 * llama3.2 often put an amount in the wrong range; here the comparison is exact
 * and the model only has to write the sentence. Pure functions, so every rule
 * can be unit tested without Ollama.
 */
public final class RangeChecker {

    // A euro amount: €18, €4,000, €0.43. The first alternative needs at least one
    // comma group, so a plain "4000" falls through to \d+. One capture group, so the
    // range patterns below can reuse it
    private static final String EURO = "€\\s?((?:\\d{1,3}(?:,\\d{3})+|\\d+)(?:\\.\\d+)?)";
    private static final Pattern AMOUNT = Pattern.compile(EURO);

    // The range wordings used in the policies. Read in this order: the combined
    // "or more but under" first, so its parts aren't read again as two ranges
    private static final Pattern BETWEEN = Pattern.compile(EURO + " or more but under " + EURO, Pattern.CASE_INSENSITIVE);
    private static final Pattern OR_MORE = Pattern.compile(EURO + " or more", Pattern.CASE_INSENSITIVE);
    private static final Pattern OR_LESS = Pattern.compile(EURO + " or less", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNDER = Pattern.compile("under " + EURO, Pattern.CASE_INSENSITIVE);
    private static final Pattern UP_TO = Pattern.compile("up to " + EURO, Pattern.CASE_INSENSITIVE);
    private static final Pattern OVER = Pattern.compile("over " + EURO, Pattern.CASE_INSENSITIVE);

    private static final double NO_LIMIT = Double.POSITIVE_INFINITY;

    /**
     * One range from a policy sentence, with the words it came from. Whether each
     * end is included matters at the boundary: "under €1,000" excludes €1,000,
     * "€1,000 or more" includes it.
     */
    public record Range(String phrase, double low, boolean includesLow, double high, boolean includesHigh) {

        public boolean contains(double amount) {
            boolean aboveLow = includesLow ? amount >= low : amount > low;
            boolean belowHigh = includesHigh ? amount <= high : amount < high;
            return aboveLow && belowHigh;
        }
    }

    // Utility class: only static methods, like AnswerScorer
    private RangeChecker() {
    }

    /**
     * The one euro amount in the question, or empty. With two or more amounts
     * (e.g. a running total plus a new purchase) there is no single number to
     * compare, so no hint is given rather than guessing which one matters.
     */
    public static OptionalDouble findAmount(String question) {
        Matcher matcher = AMOUNT.matcher(question);
        if (!matcher.find()) {
            return OptionalDouble.empty();
        }
        double amount = parse(matcher.group(1));
        if (matcher.find()) {
            return OptionalDouble.empty();
        }
        return OptionalDouble.of(amount);
    }

    /**
     * Every range a paragraph states in words. Amounts without a range word
     * ("€62 per day") are not limits on the question's amount, so they are skipped.
     */
    public static List<Range> findRanges(String paragraph) {
        List<Range> ranges = new ArrayList<>();
        boolean[] used = new boolean[paragraph.length()];
        collect(BETWEEN, paragraph, used, ranges,
                m -> new Range(m.group(), parse(m.group(1)), true, parse(m.group(2)), false));
        collect(OR_MORE, paragraph, used, ranges,
                m -> new Range(m.group(), parse(m.group(1)), true, NO_LIMIT, false));
        collect(OR_LESS, paragraph, used, ranges,
                m -> new Range(m.group(), -NO_LIMIT, false, parse(m.group(1)), true));
        collect(UNDER, paragraph, used, ranges,
                m -> new Range(m.group(), -NO_LIMIT, false, parse(m.group(1)), false));
        collect(UP_TO, paragraph, used, ranges,
                m -> new Range(m.group(), -NO_LIMIT, false, parse(m.group(1)), true));
        collect(OVER, paragraph, used, ranges,
                m -> new Range(m.group(), parse(m.group(1)), false, NO_LIMIT, false));
        return ranges;
    }
    

    /**
     * One line per range in the retrieved paragraphs, saying whether the question's
     * amount is inside or outside it, e.g.
     * €4,000 is inside "€1,000 or more but under €10,000" [procurement_policy.txt#4].
     * Empty when the question has no single amount or no paragraph states a range,
     * so those prompts stay exactly as before.
     */
    public static List<String> hints(String question, List<EmbeddingScore> results) {
        List<String> lines = new ArrayList<>();
        OptionalDouble amount = findAmount(question);
        if (amount.isEmpty()) {
            return lines;
        }
        double value = amount.getAsDouble();
        for (EmbeddingScore result : results) {
            TextChunk chunk = result.getChunk();
            for (Range range : findRanges(chunk.getContent())) {
                String position = range.contains(value) ? "inside" : "outside";
                lines.add(format(value) + " is " + position + " \"" + range.phrase() + "\" [" + chunk.getKey() + "]");
            }
        }
        return lines;
    }

    // Written like the policies: €4,000 and €18 without decimals, €0.43 with them.
    // Locale.ROOT gives a comma for thousands whatever the computer's language is
    static String format(double amount) {
        String pattern = amount == Math.rint(amount) ? "€%,.0f" : "€%,.2f";
        return String.format(Locale.ROOT, pattern, amount);
    }

    // Adds a range for each match that doesn't overlap text an earlier pattern
    // already used, then marks its characters as used
    private static void collect(Pattern pattern, String text, boolean[] used, List<Range> ranges,
            Function<Matcher, Range> toRange) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            boolean overlaps = false;
            for (int i = matcher.start(); i < matcher.end(); i++) {
                overlaps |= used[i];
            }
            if (overlaps) {
                continue;
            }
            for (int i = matcher.start(); i < matcher.end(); i++) {
                used[i] = true;
            }
            ranges.add(toRange.apply(matcher));
        }
    }

    // "4,000" becomes 4000.0
    static double parse(String amount) {
        return Double.parseDouble(amount.replace(",", ""));
    }
}