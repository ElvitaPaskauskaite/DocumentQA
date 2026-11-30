package com.example.documentqa;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// POST /documents and DELETE /documents/{name}: add, replace or remove one policy while
// the API runs. Like QuestionController, it only translates between JSON and the service
// that does the work, so the logic stays testable without Spring.
@RestController
public class DocumentController {

	// The JSON body the client sends: {"name": "...", "content": "...", "group": "FINANCE"}.
	// group is optional; without it everyone may see the document
	public record DocumentRequest(String name, String content, String group) {}

	// What the client gets back: how many chunks of the document are now searchable
	public record DocumentResponse(String name, int chunks) {}

	private final DocumentService documentService;

	// Spring passes in the DocumentService bean from PipelineConfig
	public DocumentController(DocumentService documentService) {
		this.documentService = documentService;
	}

	// Adds the document, or replaces it if one with the same name is already indexed
	@PostMapping("/documents")
	public DocumentResponse upload(@RequestBody DocumentRequest request) throws Exception {
		// No group in the request means a document for everyone
		String group = request.group() == null ? TextChunk.EVERYONE : request.group();
		int chunks = documentService.upload(request.name(), request.content(), group);
		return new DocumentResponse(request.name(), chunks);
	}

	// 204 when something was removed, 404 when there was no such document, so the client
	// can tell a deletion from a typo in the name
	@DeleteMapping("/documents/{name}")
	public ResponseEntity<Void> delete(@PathVariable String name) {
		if (documentService.delete(name) == 0) {
			return ResponseEntity.notFound().build();
		}
		return ResponseEntity.noContent().build();
	}

	// DocumentService rejects a bad name or empty text with IllegalArgumentException.
	// That's the client's mistake, so 400 with the reason
	@ExceptionHandler(IllegalArgumentException.class)
	public ResponseEntity<String> badRequest(IllegalArgumentException e) {
		return ResponseEntity.badRequest().body(e.getMessage());
	}

	// Embedding the upload needs Ollama; if it's down, 503 as for questions
	@ExceptionHandler(IOException.class)
	public ResponseEntity<String> ollamaUnavailable(IOException e) {
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
				.body("The embedding model service is unavailable. Try again later.");
	}
}