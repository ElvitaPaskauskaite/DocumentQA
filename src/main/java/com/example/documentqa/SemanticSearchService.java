package com.example.documentqa;

import java.util.ArrayList;
import java.util.List;

// Turns text into vectors (EmbeddingModel) and asks the VectorStore for the closest ones.
// It no longer stores or scans vectors itself.
public class SemanticSearchService {

	// Can swap BagOfWords for Ollama without changing this class
	private final EmbeddingModel model;

	// Can swap in-memory for a database without changing this class
	private final VectorStore store;

	// Both dependencies are passed in: this class only knows the interfaces
	public SemanticSearchService(EmbeddingModel model, VectorStore store) {
		this.model = model;
		this.store = store;
	}

	// Embed every chunk first, then replace the store's contents. If an embedding fails,
	// the store keeps the chunks it had before instead of being left half-filled.
	public void index(List<TextChunk> chunks) throws Exception {
		List<double[]> vectors = embedAll(chunks);

		store.clear(); // start over if index is called again
		store.addAll(chunks, vectors);
	}

	// Replace one document's chunks. Embeds the new chunks first, so a failed embedding
	// leaves the old version searchable; only then removes the old chunks and adds the new
	public void replaceDocument(String sourceName, List<TextChunk> chunks) throws Exception {
		for (TextChunk chunk : chunks) {
			if (!chunk.getSourceName().equals(sourceName)) {
				throw new IllegalArgumentException(chunk.getKey() + " does not belong to " + sourceName);
			}
		}
		List<double[]> vectors = embedAll(chunks);
		store.removeSource(sourceName);
		store.addAll(chunks, vectors);
	}

	// Remove one document. Returns how many chunks were removed; 0 means no such document
	public int removeDocument(String sourceName) {
		return store.removeSource(sourceName);
	}

	// One vector per chunk, in the same order, so they can be passed to addAll together
	private List<double[]> embedAll(List<TextChunk> chunks) throws Exception {
		List<double[]> vectors = new ArrayList<>();
		for (TextChunk chunk : chunks) {
			vectors.add(model.embed(chunk.getContent())); // text -> numbers
		}
		return vectors;
	}

	// Embed the question and let the store return the best topK. No access filter:
	// for Main and the Evaluator, where every document is for everyone
	public List<EmbeddingScore> search(String query, int topK) throws Exception {
		return store.search(embedQuery(query), topK);
	}

	// Same as search(), but drops chunks scoring below minScore,
	// so off-topic questions return nothing instead of noise
	public List<EmbeddingScore> search(String query, int topK, double minScore) throws Exception {
		return aboveMinScore(search(query, topK), minScore);
	}

	// For one asker: only chunks their group may see are ranked at all (used by the REST API)
	public List<EmbeddingScore> search(String query, int topK, double minScore, String group) throws Exception {
		return aboveMinScore(store.search(embedQuery(query), topK, group), minScore);
	}

	private double[] embedQuery(String query) throws Exception {
		// Searching before indexing would silently return nothing useful
		if (store.size() == 0) {
			throw new IllegalStateException("No chunks indexed. Call index() first.");
		}
		// Embed the question with the same model used for the chunks
		return model.embed(query);
	}

	private static List<EmbeddingScore> aboveMinScore(List<EmbeddingScore> top, double minScore) {
		List<EmbeddingScore> filtered = new ArrayList<>();
		for (EmbeddingScore s : top) {
			if (s.getScore() >= minScore) {
				filtered.add(s);
			}
		}
		return filtered;
	}
}
