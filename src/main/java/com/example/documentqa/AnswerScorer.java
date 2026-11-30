package com.example.documentqa;

import java.util.Locale;
import java.util.List;

/**
 * Scoring rules for the evaluation. Each method compares one Answer with the
 * result written in advance in an EvalQuestion. They are pure functions (no
 * model calls, no files), so every rule can be unit tested exactly.
 */
public final class AnswerScorer {

    // Utility class: only static methods, so it is never instantiated
    private AnswerScorer() {
    }

    /** Retrieval check: was at least one expected chunk among the retrieved sources? */
    public static boolean retrievedExpectedSource(EvalQuestion question, Answer answer) {
        return answer.sources().stream()
                .map(source -> source.getChunk().getKey())
                .anyMatch(question.expectedSources()::contains);
    }

    /**
     * Citation check: did the answer cite at least one expected chunk?
     * Reuses Answer.citedSources() so "cited" has one definition in the project.
     */
    public static boolean citedExpectedSource(EvalQuestion question, Answer answer) {
        return answer.citedSources().stream()
                .map(source -> source.getChunk().getKey())
                .anyMatch(question.expectedSources()::contains);
    }

    /**
     * Answer check: every fact group must appear, but any one alternative in
     * a group is enough (["three", "3"]). Case-insensitive substring match:
     * crude on purpose, so the results are checked by hand as well.
     */
    public static boolean containsExpectedFacts(EvalQuestion question, Answer answer) {
        // Remove citation labels first: "[procurement_policy.txt#3]" contains "3",
        // which made a wrong "one quote" answer pass the ["three", "3"] check
        String text = answer.text().replaceAll("\\[[^\\]]*\\]", "").toLowerCase(Locale.ROOT);
        return question.expectedFacts().stream()
                .allMatch(group -> group.stream()
                        .anyMatch(fact -> text.contains(fact.toLowerCase(Locale.ROOT))));
    }

    /**
     * Refusal check: either the model's refusal sentence from PromptBuilder, or
     * AnswerService's message when nothing passed the minimum score.
     */
    public static boolean refused(Answer answer) {
        // Models sometimes write a curly apostrophe (’) instead of '
        String text = answer.text().toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        return text.contains("i don't know")
                || text.contains("couldn't find anything relevant");
    }

    // Phrases that turn an answer into a "no". The bare word "not" is left out on
    // purpose, because yes answers use it too ("yes, as long as it's not over €50")
    private static final List<String> NEGATIVES = List.of(
            "cannot", "can't", "not allowed", "not permitted", "may not", "must not");

    /**
     * Yes/no check, only for questions with an expectedAnswer (the others always pass).
     * An answer counts as "no" if its first word is "no" or it contains a clear
     * negative, and as "yes" otherwise. A refusal is neither, so it never matches.
     */
    public static boolean matchesExpectedAnswer(EvalQuestion question, Answer answer) {
        if (question.expectedAnswer() == null) {
            return true;
        }
        if (refused(answer)) {
            return false;
        }
        String text = answer.text().toLowerCase(Locale.ROOT).replace('\u2019', '\'');
        // \b = end of a word, so "none" or "normally" at the start doesn't count as "no".
        // (?s) lets .* run over line breaks in a longer answer
        boolean saysNo = text.matches("(?s)no\\b.*") || NEGATIVES.stream().anyMatch(text::contains);
        return question.expectedAnswer().equals(saysNo ? "no" : "yes");
    }
}