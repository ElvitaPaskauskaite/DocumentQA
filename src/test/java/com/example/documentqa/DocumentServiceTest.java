package com.example.documentqa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Real TextSplitter and in-memory store, fake embedder (no Ollama)
class DocumentServiceTest {

    private static final String TWO_PARAGRAPHS =
            "Staff may work from home 2 days a week.\n\nAsk your line manager first.";

    private VectorStore store;
    private DocumentService service;

    @BeforeEach
    void setUp() {
        FakeEmbeddingModel model = new FakeEmbeddingModel()
                .with("Staff may work from home 2 days a week.", 1, 0)
                .with("Ask your line manager first.", 0, 1);
        store = new InMemoryVectorStore();
        service = new DocumentService(new TextSplitter(120, 20), new SemanticSearchService(model, store));
    }

    @Test
    void uploadSplitsAndStoresTheDocument() throws Exception {
        assertEquals(2, service.upload("remote_work_policy.txt", TWO_PARAGRAPHS));

        assertEquals(2, store.size());
        assertEquals("remote_work_policy.txt#1",
                store.search(new double[] {1, 0}, 1).get(0).getChunk().getKey());
    }

    @Test
    void uploadingAgainReplacesTheOldVersion() throws Exception {
        service.upload("remote_work_policy.txt", TWO_PARAGRAPHS);

        // The new version drops the second paragraph, so its old chunk must go too
        assertEquals(1, service.upload("remote_work_policy.txt", "Staff may work from home 2 days a week."));

        assertEquals(1, store.size());
    }

    @Test
    void badNamesAndEmptyTextAreRejected() {
        for (String name : new String[] {"../secret.txt", "Policy.TXT", "notes.md", "", null}) {
            assertThrows(IllegalArgumentException.class, () -> service.upload(name, TWO_PARAGRAPHS));
        }
        assertThrows(IllegalArgumentException.class, () -> service.upload("remote_work_policy.txt", "  "));
        assertEquals(0, store.size());
    }

    @Test
    void deleteRemovesTheDocument() throws Exception {
        service.upload("remote_work_policy.txt", TWO_PARAGRAPHS);

        assertEquals(2, service.delete("remote_work_policy.txt"));
        assertEquals(0, service.delete("remote_work_policy.txt"));   // already gone
        assertEquals(0, store.size());
    }

    @Test
    void uploadedChunksCarryTheirGroup() throws Exception {
        service.upload("finance_rules.txt", TWO_PARAGRAPHS, "FINANCE");

        assertEquals(0, store.search(new double[] {1, 0}, 3, "HR").size());
        assertEquals(2, store.search(new double[] {1, 0}, 3, "FINANCE").size());
    }
}