package com.example.documentqa;

import java.util.List;

/**
 * One evaluation question from eval/questions.json, with the result that is
 * expected before the system is run. Field names match the JSON keys, so
 * Jackson can build it directly.
 *
 * expectedFacts is a list of groups: every group must appear in the answer,
 * but any one word from a group is enough (e.g. ["three", "3"]).
 * 
 * expectedAnswer is "yes" or "no" for yes/no questions, and null otherwise.
 * The fact check alone can't judge these: "50" appears in "yes, it's under €50"
 * and in "no, it's over €50".
 */
public record EvalQuestion(
        String id,
        String question,
        boolean answerable,
        List<String> expectedSources,
        List<List<String>> expectedFacts,
        String tests,
        String expectedAnswer) {

    // Defensive copies make the question immutable, so scoring code can't
    // change the expected results by accident. List.copyOf also rejects
    // nulls, so a missing field in the JSON fails at load time.
    public EvalQuestion {
        expectedSources = List.copyOf(expectedSources);
        expectedFacts = expectedFacts.stream().map(List::copyOf).toList();
        // Optional: only yes/no questions set it. Anything other than "yes" or "no"
        // is a typo in the JSON, so loading fails instead of scoring wrongly
        if (expectedAnswer != null && !expectedAnswer.equals("yes") && !expectedAnswer.equals("no")) {
            throw new IllegalArgumentException(id + ": expectedAnswer must be \"yes\" or \"no\", got " + expectedAnswer);
        }
    }
}
