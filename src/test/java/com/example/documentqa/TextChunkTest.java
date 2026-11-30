package com.example.documentqa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TextChunkTest {

    @Test
    void chunkWithoutAGroupIsVisibleToEveryone() {
        assertEquals("ALL", new TextChunk("doc.txt", 1, "text").getAccessGroup());
    }

    @Test
    void groupMustBeUpperCaseLetters() {
        assertEquals("FINANCE", new TextChunk("doc.txt", 1, "text", "FINANCE").getAccessGroup());
        assertThrows(IllegalArgumentException.class, () -> new TextChunk("doc.txt", 1, "text", "finance"));
        assertThrows(IllegalArgumentException.class, () -> new TextChunk("doc.txt", 1, "text", null));
    }

    @Test
    void everyoneSeesAllChunksAndGroupsSeeTheirOwn() {
        TextChunk finance = new TextChunk("f.txt", 1, "x", "FINANCE");
        assertTrue(new TextChunk("d.txt", 1, "x").isVisibleTo("HR"));
        assertTrue(finance.isVisibleTo("FINANCE"));
        assertFalse(finance.isVisibleTo("HR"));
        assertFalse(finance.isVisibleTo("ALL"));
    }
}