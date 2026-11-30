package com.example.documentqa;
import java.util.ArrayList;
import java.util.List;

// Adds, replaces and removes single documents while the app runs, so a changed policy
// doesn't need a restart and a full re-index. The REST API's document endpoints call this.
// Splitting and embedding use the same classes as start-up, so an uploaded document is
// chunked exactly like the ones in documents/.
public class DocumentService {

	// Plain file names like those in documents/: lower-case letters, digits and _, ending
	// in .txt. Rules out paths such as "../secret.txt" and odd characters in chunk keys
	private static final String NAME_PATTERN = "[a-z0-9_]+\\.txt";

	private final TextSplitter splitter;
	private final SemanticSearchService search;

	public DocumentService(TextSplitter splitter, SemanticSearchService search) {
		this.splitter = splitter;
		this.search = search;
	}

	// Uploads a document everyone may see
	public int upload(String name, String content) throws Exception {
		return upload(name, content, TextChunk.EVERYONE);
	}

	// Splits and embeds the text, tags every chunk with the access group, then replaces any
	// older version of the document. Returns how many chunks it was split into
	public int upload(String name, String content, String group) throws Exception {
		checkName(name);
		if (content == null || content.isBlank()) {
			throw new IllegalArgumentException("Document " + name + " has no text");
		}
		List<TextChunk> chunks = new ArrayList<>();
		for (TextChunk chunk : splitter.split(new Document(name, content))) {
			// TextChunk rejects a badly written group, which reaches the client as a 400
			chunks.add(new TextChunk(chunk.getSourceName(), chunk.getPosition(), chunk.getContent(), group));
		}
		search.replaceDocument(name, chunks);
		return chunks.size();
	}

	// Returns how many chunks were removed; 0 means there was no such document
	public int delete(String name) {
		checkName(name);
		return search.removeDocument(name);
	}

	// IllegalArgumentException means the caller sent something wrong, so the API can answer 400
	private static void checkName(String name) {
		if (name == null || !name.matches(NAME_PATTERN)) {
			throw new IllegalArgumentException("Document name must look like policy_name.txt, got: " + name);
		}
	}
}