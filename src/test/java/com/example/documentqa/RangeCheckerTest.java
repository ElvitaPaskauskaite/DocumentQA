package com.example.documentqa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import java.util.List;
import org.junit.jupiter.api.Test;

// Made-up questions and the main set's wording only: the new held-out
// questions must not be used while building this
class RangeCheckerTest {

    @Test
    void findsAmountWithThousandsSeparator() {
        assertEquals(4000.0, RangeChecker.findAmount("How many quotes for a €4,000 laptop?").getAsDouble());
    }

    @Test
    void findsAmountsWithoutCommasAndWithDecimals() {
        assertEquals(4000.0, RangeChecker.findAmount("A €4000 laptop").getAsDouble());
        assertEquals(12.0, RangeChecker.findAmount("A €12 lunch").getAsDouble());
        assertEquals(0.43, RangeChecker.findAmount("Is it €0.43 per km?").getAsDouble());
    }

    @Test
    void noEuroAmountGivesEmpty() {
        // Hours, days and dates are numbers too, but not amounts
        assertTrue(RangeChecker.findAmount("Which class for a 4-hour flight on 2 January?").isEmpty());
    }

    @Test
    void twoAmountsGiveEmptyInsteadOfGuessing() {
        assertTrue(RangeChecker.findAmount("I paid €40 and then €60 for taxis.").isEmpty());
    }

    @Test
    void combinedRangeIsReadOnceNotAsTwoRanges() {
        var ranges = RangeChecker.findRanges("Purchases of €1,000 or more but under €10,000 need three written quotes.");
        assertEquals(1, ranges.size());
        assertTrue(ranges.get(0).contains(1000));
        assertTrue(ranges.get(0).contains(4000));
        assertFalse(ranges.get(0).contains(10000));
    }

    @Test
    void underExcludesTheLimit() {
        // The boundary llama3.2 got wrong: exactly €1,000 is not "under €1,000"
        var range = RangeChecker.findRanges("Purchases under €1,000 need one quote.").get(0);
        assertTrue(range.contains(999.99));
        assertFalse(range.contains(1000));
    }

    @Test
    void orMoreIncludesTheLimit() {
        var range = RangeChecker.findRanges("Purchases of €10,000 or more must go to tender.").get(0);
        assertTrue(range.contains(10000));
        assertFalse(range.contains(9999));
    }

    @Test
    void orLessIncludesTheLimit() {
        var range = RangeChecker.findRanges("A gift may be accepted only if its value is €50 or less.").get(0);
        assertTrue(range.contains(50));
        assertFalse(range.contains(80));
    }

    @Test
    void upToAndOverInOneParagraph() {
        // Made-up wording: both phrases in one sentence, read as two separate ranges
        var ranges = RangeChecker.findRanges("Taxis are paid up to €40, and parking over €15 needs a receipt.");
        assertEquals(2, ranges.size());
        var upTo = ranges.get(0);
        var over = ranges.get(1);
        assertTrue(upTo.contains(40));
        assertFalse(upTo.contains(41));
        assertFalse(over.contains(15));
        assertTrue(over.contains(16));
    }

    @Test
    void amountsWithoutARangeWordAreIgnored() {
        assertTrue(RangeChecker.findRanges("The meal allowance is €62 per day.").isEmpty());
    }
    

    // A retrieved paragraph as AnswerService would pass it; the score doesn't matter here
    private static EmbeddingScore paragraph(String file, int position, String text) {
        return new EmbeddingScore(new TextChunk(file, position, text), 0.7);
    }

    private static final List<EmbeddingScore> PURCHASE_RULES = List.of(
            paragraph("procurement_policy.txt", 3, "Purchases under €1,000 need one quote."),
            paragraph("procurement_policy.txt", 4, "Purchases of €1,000 or more but under €10,000 need three written quotes."));

    @Test
    void hintsSayWhichRangeContainsTheAmount() {
        // The main set's €4,000 laptop: llama3.2 kept answering from #3
        assertEquals(List.of(
                "€4,000 is outside \"under €1,000\" [procurement_policy.txt#3]",
                "€4,000 is inside \"€1,000 or more but under €10,000\" [procurement_policy.txt#4]"),
                RangeChecker.hints("How many quotes do I need for a €4,000 laptop?", PURCHASE_RULES));
    }

    @Test
    void hintsGetTheBoundaryRight() {
        // Exactly €1,000 belongs to "or more", not "under"
        assertEquals(List.of(
                "€1,000 is outside \"under €1,000\" [procurement_policy.txt#3]",
                "€1,000 is inside \"€1,000 or more but under €10,000\" [procurement_policy.txt#4]"),
                RangeChecker.hints("A purchase of exactly €1,000?", PURCHASE_RULES));
    }

    @Test
    void noAmountOrNoRangeGivesNoHints() {
        assertTrue(RangeChecker.hints("Who approves purchases?", PURCHASE_RULES).isEmpty());
        assertTrue(RangeChecker.hints("Is €12 enough?",
                List.of(paragraph("travel_expenses_policy.txt", 6, "The meal allowance is €62 per day."))).isEmpty());
    }

    @Test
    void formatsAmountsLikeThePolicies() {
        assertEquals("€4,000", RangeChecker.format(4000));
        assertEquals("€0.43", RangeChecker.format(0.43));
    }
}
