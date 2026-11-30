# Evaluation results

Each run asks the 20 questions in `questions.json` (15 answerable, 5 unanswerable) and scores every answer with `AnswerScorer`. Every "yes" for answer facts was also checked by hand. Small fictional set of 3 policies (39 chunks); results only apply to these settings. Problems first noticed by hand, before measuring, are in `observations.md`.

## Baseline 

**Settings:** nomic-embed-text, llama3.2 at temperature 0, 39 chunks (max 120 words, overlap 20), top-k 3, min-score 0.5.

| Measure | Result |
|---|---|
| Expected chunk retrieved (top 3) | 15/15 |
| Expected chunk cited | 11/15 |
| Answer contains the expected facts | 10/15 |
| Answerable question wrongly refused | 1/15 |
| Unanswerable question correctly refused | 5/5 |

Two runs gave word-for-word identical answers.

**Failures (all in the answer step, none in retrieval):**
| Question | What went wrong |
|---|---|
| proc-01 (€4,000 laptop) | Said one quote; put €4,000 in the "under €1,000" range |
| proc-02 (exactly €1,000) | Said one quote; €1,000 is in the "€1,000 or more" range |
| proc-04 (€25,000 purchase) | Answered from the travel rule for expenses over €25 |
| leave-02 (carry over leave) | Gave the 5 days but left out the 31 March deadline |
| leave-04 (Finance, 2 January) | Refused, though the quarter-close rule was retrieved |

**Pattern:** retrieval is not the problem. 4 of the 5 failures involve comparing an amount or date against a rule.

**Scoring note:** the first run reported 12/15 for answer facts. Checking by hand showed the fact check was counting the "3" inside the citation label `#3`; fixed before this baseline (see `DEBUGGING.md` #7).

## Experiment 1: prompt line for comparing amounts and dates

**Change:** one prompt line added: "If the question contains an amount or a date, compare it with the limits in each paragraph and answer from the paragraph whose range includes it." Everything else as in the baseline.

| Measure | Baseline | With the line |
|---|---|---|
| Expected chunk retrieved (top 3) | 15/15 | 15/15 |
| Expected chunk cited | 11/15 | 12/15 |
| Answer contains the expected facts | 10/15 | 11/15 |
| Answerable question wrongly refused | 1/15 | 1/15 |
| Unanswerable question correctly refused | 5/5 | 5/5 |

**What changed:** proc-04 (€25,000) is now answered from the procurement rule instead of the travel rule for expenses over €25. No previously correct answer got worse.

**What didn't:** proc-01 (€4,000) and proc-02 (exactly €1,000), the questions the line was aimed at, still answer "one quote". leave-02 and leave-04 are unchanged.

**Decision:** kept. A small gain (one question) on a small set, so it is weak evidence; the target failure is not fixed.

## Experiment 2: only the top paragraph (top-k 1)

**Change:** top-k 3 → 1, on top of Experiment 1. The idea: proc-01 and proc-02 had the right paragraph first but answered from the second one.

| Measure | Experiment 1 (top-k 3) | Top-k 1 |
|---|---|---|
| Expected chunk retrieved | 15/15 (top 3) | 12/15 (top 1) |
| Expected chunk cited | 12/15 | 10/15 |
| Answer contains the expected facts | 11/15 | 8/15 |
| Answerable question wrongly refused | 1/15 | 3/15 |
| Unanswerable question correctly refused | 5/5 | 5/5 |

**What changed:** proc-02 (exactly €1,000) is now correct. proc-01 (€4,000) cited the right paragraph but said "two quotes", a number not in it, so the model misreads the rule even without the distracting paragraph. proc-03, leave-01 and leave-03 lost their right paragraph (ranked 2nd or 3rd); leave-01 invented "26 days". proc-05 was refused.

**Also measured:** the right paragraph is ranked first for 12/15 questions and in the top 3 for 15/15.

**Decision:** rejected, top-k back to 3. Fewer paragraphs removes the distraction but loses too many right answers.

**Note:** experiments are run one at a time on top of the best setup so far, so combinations of changes are not tested.

## Experiment 3: larger chat model (llama3.1:8b)

**Change:** chat model llama3.2 → llama3.1:8b, on top of Experiment 1. Only a setting changed (the model name in `application.properties`); no code.

| Measure | Experiment 1 (llama3.2) | llama3.1:8b |
|---|---|---|
| Expected chunk retrieved (top 3) | 15/15 | 15/15 |
| Expected chunk cited | 12/15 | 13/15 |
| Answer contains the expected facts (scorer) | 11/15 | 12/15 |
| Answer correct, checked by hand | 11/15 | 11/15 |
| Answerable question wrongly refused | 1/15 | 1/15 |
| Unanswerable question correctly refused | 5/5 | 5/5 |

**What changed:** proc-01 (€4,000 laptop), wrong in every earlier run, is now correct. proc-05 broke: it said an €80 gift *can* be accepted ("€30 less than the allowed €50"). The scorer counted that as correct because "50" appears in it; the hand check caught it.

**Decision:** rejected, back to llama3.2. Same result by hand, a much larger and slower model, and its new mistake is a confident wrong "yes".

## Experiment 4: word-count embeddings instead of nomic-embed-text

**Change:** the embedding model swapped for the bag-of-words baseline (counts shared words, no meaning), on top of Experiment 1. Run twice: with the usual min-score 0.5, and with no threshold (0.0), because bag-of-words scores are lower overall and 0.5 was chosen for nomic-embed-text.

| Measure | nomic-embed-text | Bag-of-words, min-score 0.5 | Bag-of-words, no threshold |
|---|---|---|---|
| Expected chunk retrieved (top 3) | 15/15 | 6/15 | 10/15 |
| Expected chunk cited | 12/15 | 5/15 | 8/15 |
| Answer contains the expected facts | 11/15 | 5/15 | 6/15 |
| Answerable question wrongly refused | 1/15 | 10/15 | 7/15 |
| Unanswerable question correctly refused | 5/5 | 5/5 | 5/5 |

**What it shows:** even without a threshold, word counting finds the right paragraph for only 10/15 questions. It misses when the question uses different words from the policy ("€4,000 laptop" vs "purchases", "flight" vs "flights"). With no threshold all 5 unanswerable questions reached the model and were still refused, so the prompt's refusal instruction, not min-score, is what prevents guessing here.

**Decision:** nomic-embed-text stays. The baseline exists to show what the embedding model adds: +5 questions retrieved and +5 answered correctly over the fairest bag-of-words run.

## Held-out check (final setup, run once)

**Setup:** the final configuration: Experiment 1 (nomic-embed-text, llama3.2 at temperature 0, top-k 3, min-score 0.5, comparison prompt line). Questions: `heldout.json`, 5 questions on rules the main set doesn't use, never used for tuning.

| Measure | Main set (by hand) | Held-out, scorer | Held-out, by hand |
|---|---|---|---|
| Expected chunk retrieved (top 3) | 15/15 | 4/4 | 4/4 |
| Expected chunk cited | 12/15 | 4/4 | 4/4 |
| Answer correct | 11/15 | 4/4 | 2/4 |
| Unanswerable question correctly refused | 5/5 | 1/1 | 1/1 |

**Failures:** held-01 said a €700 purchase is "below the €500 limit"; held-03 said a taxi at 23:30 can't be claimed because taxis are only reimbursed "after 22:00". Both are comparison errors, the same type as on the main set. held-04 got a two-step sum right (23 + 2 = 25) and held-02 worked out that Germany is outside Ireland.

**Conclusion:** retrieval holds up on unseen questions. The weak point on both sets is the model comparing an amount or time with a rule, and the prompt line did not fix that in general. Four answerable questions are too few to measure overfitting on their own; the value of this check is that it shows the same pattern as the main set.

## Experiment 5: vector store in SAP HANA Cloud

**Change:** `vector.store=memory` → `hana`, on top of the final setup (Experiment 1). The 39 chunk vectors are stored in a `REAL_VECTOR` column in an SAP HANA Cloud trial instance (US East), and the top 3 paragraphs are ranked by HANA's `COSINE_SIMILARITY` instead of my Java code. Everything else is unchanged.

| Measure | In memory (Experiment 1) | SAP HANA Cloud |
|---|---|---|
| Expected chunk retrieved (top 3) | 15/15 | 15/15 |
| Expected chunk cited | 12/15 | 12/15 |
| Answer contains the expected facts | 11/15 | 11/15 |
| Answerable question wrongly refused | 1/15 | 1/15 |
| Unanswerable question correctly refused | 5/5 | 5/5 |

**What changed:** nothing in the results: the same totals and the same four failures (proc-01, proc-02, leave-02, leave-04). A spot check of the €600 chair question through the REST API gave the same answer, word for word, from the same three paragraphs. Scores differed only around the 8th decimal place, because HANA stores single-precision numbers. The two closest paragraphs were 0.0001 apart, far more than that difference, so the ranking can't change at this precision.

**Cost:** starting the API on HANA took 19 s instead of under 1 s, because the 39 vectors are uploaded one at a time to a server in the US. Each question is then a single search query.

**Decision:** kept as an option; in-memory stays the default so documents stay local unless HANA is chosen. At 39 paragraphs the database adds no quality, as expected. What it adds is that the vectors persist and the search runs in a database that can hold far more of them, next to other business data.

## Scorer change: checking yes/no answers

The keyword check passed a wrong yes/no answer 3 times (proc-05 in Experiment 3, held-01, held-03), because the limit's number appears in both a yes and a no answer. Yes/no questions now have an `expectedAnswer` ("yes" or "no", checked against the policy wording): proc-05, leave-02 and leave-04 in the main set, held-01 and held-03 in the held-out set. An answer counts as "no" if it starts with "no" or contains a clear negative such as "cannot"; a refusal counts as neither.

**Re-scored on the final setup:** answer correct 11/15 by the scorer, the same as the hand check, with the same answers word for word as the run before the change. None of the current answers was a wrong yes/no, so the number didn't move. Unit tests built around the recorded phrases of the three wrong answers show that the new check rejects them. The held-out set was labelled but not re-run, so it has still been used only once.

## Experiment 6: amount comparisons done in Java

**Change:** `RangeChecker` finds the one euro amount in the question, reads the ranges in each retrieved paragraph from the policy wording ("under", "or more", "or less", "up to", "over") and decides in Java whether the amount is inside each one. With `prompt.comparison-hints=true` these results are added to the prompt, e.g. `€4,000 is inside "€1,000 or more but under €10,000" [procurement_policy.txt#4]`. Questions without exactly one amount get the old prompt. Everything else is the final setup. The new held-out set (`heldout-comparisons.json`, 7 questions comparing an amount, days or a date with a rule) was committed before this code, and the code was committed before any run.

| Measure (by hand) | Main, off | Main, on | New held-out, off | New held-out, on | Old held-out, on (second use) |
|---|---|---|---|---|---|
| Expected chunk retrieved (top 3) | 15/15 | 15/15 | 7/7 | 7/7 | 4/4 |
| Expected chunk cited | 12/15 | 11/15 | 6/7 | 6/7 | 3/4 |
| Answer correct | 11/15 | 10/15 | 3/7 | 2/7 | 2/4 |
| Answerable question wrongly refused | 1/15 | 2/15 | 1/7 | 1/7 | 0/4 |

**What changed:** the model ignored hints that pointed to the right answer: proc-01 (€4,000) and proc-02 (exactly €1,000) still answered "one quote" from #3, although the hint said the amount is outside "under €1,000". It followed hints that were true but about a rule that didn't apply: cmp-05 (€190 hotel in Cork) was correct without hints, but given "€190 is inside 'up to €215'" (the limit outside Ireland) it answered "reimbursed in full"; held-01 (€700 on the company card) answered from the purchase-quote rule, because €700 is inside "under €1,000". proc-05 (€80 gift) went from correct to refused. Questions without a single amount gave the same answers as without hints. With 7 questions, one answer is the whole difference on the new held-out set.

**Scorer vs hand check:** the scorer gave 2/7 and 1/7 on the new held-out set. It missed cmp-03 both times: "You do not need an itemised receipt" is a correct "no", but "do not need" is not on the scorer's negative list. The list was not changed, because that would tune the scorer on a held-out answer. With hints, cmp-03 starts "Yes, …" and then says the receipt is not needed; it is counted as correct by its conclusion.

**Decision:** rejected; `prompt.comparison-hints` stays `false`. The comparison was never the only problem: choosing which rule applies to the question is, and each hint, though true, gave the model one more rule to choose from. Experiment 7 (dropping paragraphs whose range doesn't contain the amount) was not run: on held-01 it would drop the card rule (€700 is outside "under €500") and keep the wrong one. That is a prediction from these answers, not a measurement. A fix would need each rule to say what it applies to (cards, gifts, purchases), i.e. rules stored as structured data instead of read from sentences.

## What I'd improve next

- **Scorer:** the yes/no check is still a keyword rule. A "yes" with a negative condition ("yes, but you must not…") would be read as "no" (pinned by a unit test), so results are still checked by hand.
- **Comparisons:** moving the comparison into code (Experiment 6) didn't help, because the model still chooses which rule applies. Next would be rules stored as structured data (what each rule applies to and its range), so code can pick the rule as well as compare the amount.
- **More unanswerable questions**, so that excluding header paragraphs and tuning min-score can be measured.

## Not tested

- **Leaving header and contact paragraphs out of the index, and tuning min-score.** Refusals are already 5/5 and retrieval 15/15 on this question set, so neither change could show a measurable gain. They would need more unanswerable questions that currently slip through.