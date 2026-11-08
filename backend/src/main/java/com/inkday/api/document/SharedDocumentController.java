package com.inkday.api.document;

import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public downloads through share links. No sign-in: the unguessable 256-bit token in the URL is
 * the permission. Always served as a download, never rendered, and never cached or indexed.
 */
@RestController
class SharedDocumentController {

	private final DocumentService documents;

	SharedDocumentController(DocumentService documents) {
		this.documents = documents;
	}

	@GetMapping("/api/shared/{token}")
	ResponseEntity<Resource> download(@PathVariable String token) {
		ResponseEntity<Resource> response = DocumentController.send(this.documents.sharedFile(token), true);
		return ResponseEntity.status(response.getStatusCode())
			.headers(response.getHeaders())
			.header("X-Robots-Tag", "noindex, nofollow")
			.body(response.getBody());
	}

}
