package com.inkday.api.document;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.inkday.api.config.InkdayProperties;
import com.inkday.api.document.DocumentDtos.CreateShareRequest;
import com.inkday.api.document.DocumentDtos.DocumentResponse;
import com.inkday.api.document.DocumentDtos.DocumentUpdateRequest;
import com.inkday.api.document.DocumentDtos.ShareResponse;
import com.inkday.api.document.DocumentDtos.UploadMetadata;
import com.inkday.api.document.DocumentService.DocumentFile;
import com.inkday.api.user.AppUserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Scanned documents: upload, details, files, and share links. */
@RestController
@RequestMapping("/api/documents")
class DocumentController {

	private final DocumentService documents;

	/** The API's public address for share links; empty means "take it from the request". */
	private final String publicApiUrl;

	DocumentController(DocumentService documents, InkdayProperties properties) {
		this.documents = documents;
		this.publicApiUrl = properties.links().apiUrl().strip().replaceAll("/+$", "");
	}

	/** All documents (dated ones first, newest first), or those linked to one date, or a search. */
	@GetMapping
	List<DocumentResponse> list(@AuthenticationPrincipal AppUserPrincipal me,
			@RequestParam(required = false) LocalDate linkedDate,
			@RequestParam(required = false) @Size(max = 100) String q) {
		return this.documents.list(me.id(), linkedDate, q);
	}

	@GetMapping("/{id}")
	DocumentResponse get(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		return this.documents.get(me.id(), id);
	}

	/**
	 * Multipart upload: {@code file} (the PDF or image), optional {@code thumbnail} (a small JPEG/PNG
	 * preview) and {@code metadata} (JSON, see {@link UploadMetadata}).
	 */
	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	DocumentResponse upload(@AuthenticationPrincipal AppUserPrincipal me,
			@RequestPart("file") MultipartFile file,
			@RequestPart(name = "thumbnail", required = false) MultipartFile thumbnail,
			@Valid @RequestPart("metadata") UploadMetadata metadata) {
		return this.documents.upload(me.id(), metadata, file, thumbnail);
	}

	@PutMapping("/{id}")
	DocumentResponse update(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody DocumentUpdateRequest body) {
		return this.documents.update(me.id(), id, body);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		this.documents.delete(me.id(), id);
	}

	/** The scanned file. {@code download=true} asks the browser to save it rather than show it. */
	@GetMapping("/{id}/file")
	ResponseEntity<Resource> file(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@RequestParam(defaultValue = "false") boolean download) {
		return send(this.documents.file(me.id(), id), download);
	}

	@GetMapping("/{id}/thumbnail")
	ResponseEntity<Resource> thumbnail(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		DocumentFile thumb = this.documents.thumbnail(me.id(), id);
		return ResponseEntity.ok()
			.contentType(MediaType.IMAGE_JPEG)
			.cacheControl(CacheControl.noStore())
			.body(thumb.resource());
	}

	// --- Share links ---

	@GetMapping("/{id}/shares")
	List<ShareResponse> shares(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id) {
		return this.documents.shares(me.id(), id);
	}

	@PostMapping("/{id}/shares")
	@ResponseStatus(HttpStatus.CREATED)
	ShareResponse createShare(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id,
			@Valid @RequestBody CreateShareRequest body) {
		String baseUrl = this.publicApiUrl.isEmpty()
				? ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString() : this.publicApiUrl;
		return this.documents.createShare(me.id(), id, body.expiresIn(), baseUrl);
	}

	@DeleteMapping("/{id}/shares/{shareId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void revokeShare(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable UUID id, @PathVariable UUID shareId) {
		this.documents.revokeShare(me.id(), id, shareId);
	}

	static ResponseEntity<Resource> send(DocumentFile file, boolean download) {
		ScannedDocument doc = file.document();
		ContentDisposition disposition = (download ? ContentDisposition.attachment() : ContentDisposition.inline())
			.filename(doc.downloadName(), StandardCharsets.UTF_8)
			.build();
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(doc.getFormat().contentType()))
			.contentLength(doc.getSizeBytes())
			.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
			.cacheControl(CacheControl.noStore())
			.body(file.resource());
	}

}
