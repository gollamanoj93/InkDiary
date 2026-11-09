package com.inkday.api.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import com.inkday.api.common.BadRequestException;
import com.inkday.api.common.NotFoundException;
import com.inkday.api.common.Text;
import com.inkday.api.document.DocumentDtos.DocumentResponse;
import com.inkday.api.document.DocumentDtos.DocumentUpdateRequest;
import com.inkday.api.document.DocumentDtos.ShareDuration;
import com.inkday.api.document.DocumentDtos.ShareResponse;
import com.inkday.api.document.DocumentDtos.UploadMetadata;
import com.inkday.api.document.DocumentStorage.Kind;

import org.springframework.core.io.Resource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/** Scanned documents and their share links, always scoped to one owner. */
@Service
@Transactional
public class DocumentService {

	static final long MAX_THUMBNAIL_BYTES = 300 * 1024;

	static final int MAX_ACTIVE_SHARES = 20;

	private static final Pattern TOKEN_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{43}$");

	private final DocumentRepository documents;

	private final DocumentShareRepository shares;

	private final DocumentStorage storage;

	private final SecureRandom random = new SecureRandom();

	DocumentService(DocumentRepository documents, DocumentShareRepository shares, DocumentStorage storage) {
		this.documents = documents;
		this.shares = shares;
		this.storage = storage;
	}

	/** A document with the file to send back. */
	public record DocumentFile(ScannedDocument document, Resource resource) {
	}

	// --- Reading ---

	@Transactional(readOnly = true)
	public List<DocumentResponse> list(UUID owner, LocalDate linkedDate, String query) {
		String q = Text.clean(query);
		List<ScannedDocument> found;
		if (linkedDate != null) {
			found = this.documents.findByOwnerIdAndLinkedDateOrderByCreatedAtDesc(owner, linkedDate);
		}
		else if (q != null) {
			found = this.documents.search(owner, likePattern(q));
		}
		else {
			found = this.documents.findAllForOwner(owner);
		}
		return found.stream().map(DocumentResponse::from).toList();
	}

	@Transactional(readOnly = true)
	public DocumentResponse get(UUID owner, UUID id) {
		return DocumentResponse.from(document(owner, id));
	}

	@Transactional(readOnly = true)
	public DocumentFile file(UUID owner, UUID id) {
		ScannedDocument doc = document(owner, id);
		return new DocumentFile(doc, existing(this.storage.read(owner, id, Kind.FILE)));
	}

	@Transactional(readOnly = true)
	public DocumentFile thumbnail(UUID owner, UUID id) {
		ScannedDocument doc = document(owner, id);
		if (!doc.hasThumbnail()) {
			throw new NotFoundException("Thumbnail");
		}
		return new DocumentFile(doc, existing(this.storage.read(owner, id, Kind.THUMBNAIL)));
	}

	// --- Writing ---

	public DocumentResponse upload(UUID owner, UploadMetadata metadata, MultipartFile file, MultipartFile thumbnail) {
		byte[] bytes = bytesOf(file);
		if (bytes.length == 0) {
			throw new BadRequestException("The scanned file is empty.");
		}
		if (!metadata.format().matches(bytes)) {
			throw new BadRequestException("The file doesn't look like a " + metadata.format().value().toUpperCase(Locale.ROOT) + ".");
		}
		byte[] thumbBytes = thumbnail == null || thumbnail.isEmpty() ? null : bytesOf(thumbnail);
		if (thumbBytes != null && (thumbBytes.length > MAX_THUMBNAIL_BYTES
				|| !DocumentFormat.JPEG.matches(thumbBytes))) {
			throw new BadRequestException("The preview image must be a JPEG under 300 KB.");
		}
		int pageCount = metadata.format().isImage() ? 1 : metadata.pageCount();

		ScannedDocument doc = new ScannedDocument(owner, metadata.format(), bytes.length, pageCount, sha256Hex(bytes),
				thumbBytes != null);
		doc.describe(metadata.title().strip(), metadata.linkedDate(), Text.clean(metadata.notes()));
		doc = this.documents.saveAndFlush(doc);

		UUID id = doc.getId();
		// If the transaction rolls back after the files were written, remove them again.
		afterRollback(() -> this.storage.delete(owner, id));
		this.storage.write(owner, id, Kind.FILE, bytes);
		if (thumbBytes != null) {
			this.storage.write(owner, id, Kind.THUMBNAIL, thumbBytes);
		}
		return DocumentResponse.from(doc);
	}

	public DocumentResponse update(UUID owner, UUID id, DocumentUpdateRequest request) {
		ScannedDocument doc = document(owner, id);
		doc.describe(request.title().strip(), request.linkedDate(), Text.clean(request.notes()));
		return DocumentResponse.from(doc);
	}

	public void delete(UUID owner, UUID id) {
		ScannedDocument doc = document(owner, id);
		this.documents.delete(doc);
		afterCommit(() -> this.storage.delete(owner, id));
	}

	/** Removes every file of an account once its deletion is committed. */
	public void deleteAllFilesAfterCommit(UUID owner) {
		afterCommit(() -> this.storage.deleteAll(owner));
	}

	/** Ids of all the owner's documents, oldest first (read their files one by one with {@link #file}). */
	@Transactional(readOnly = true)
	public List<UUID> documentIds(UUID owner) {
		return this.documents.findByOwnerIdOrderByCreatedAtAsc(owner).stream().map(ScannedDocument::getId).toList();
	}

	// --- Share links ---

	@Transactional(readOnly = true)
	public List<ShareResponse> shares(UUID owner, UUID documentId) {
		document(owner, documentId);
		return this.shares.findByDocumentIdAndOwnerIdAndExpiresAtAfterOrderByCreatedAtDesc(documentId, owner, Instant.now())
			.stream()
			.map(share -> ShareResponse.from(share, null))
			.toList();
	}

	/** Creates a link and returns its URL once; only the token's hash is kept. */
	public ShareResponse createShare(UUID owner, UUID documentId, ShareDuration duration, String baseUrl) {
		document(owner, documentId);
		if (this.shares.countByDocumentIdAndExpiresAtAfter(documentId, Instant.now()) >= MAX_ACTIVE_SHARES) {
			throw new BadRequestException("This document already has " + MAX_ACTIVE_SHARES + " active links. Revoke one first.");
		}
		byte[] secret = new byte[32];
		this.random.nextBytes(secret);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
		DocumentShare share = this.shares.save(new DocumentShare(documentId, owner, sha256Hex(token),
				Instant.now().plus(duration.duration())));
		return ShareResponse.from(share, baseUrl + "/api/shared/" + token);
	}

	public void revokeShare(UUID owner, UUID documentId, UUID shareId) {
		DocumentShare share = this.shares.findByIdAndDocumentIdAndOwnerId(shareId, documentId, owner)
			.orElseThrow(() -> new NotFoundException("Share link"));
		this.shares.delete(share);
	}

	/** Resolves a public share token. Unknown, expired and revoked links all answer 404. */
	@Transactional(readOnly = true)
	public DocumentFile sharedFile(String token) {
		if (token == null || !TOKEN_PATTERN.matcher(token).matches()) {
			throw new NotFoundException("Shared document");
		}
		DocumentShare share = this.shares.findByTokenHashAndExpiresAtAfter(sha256Hex(token), Instant.now())
			.orElseThrow(() -> new NotFoundException("Shared document"));
		ScannedDocument doc = this.documents.findById(share.getDocumentId())
			.orElseThrow(() -> new NotFoundException("Shared document"));
		return new DocumentFile(doc, existing(this.storage.read(doc.getOwnerId(), doc.getId(), Kind.FILE)));
	}

	/** Removes expired share links every hour. */
	@Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
	public void purgeExpiredShares() {
		this.shares.deleteExpired(Instant.now());
	}

	// --- Helpers ---

	private ScannedDocument document(UUID owner, UUID id) {
		return this.documents.findByIdAndOwnerId(id, owner).orElseThrow(() -> new NotFoundException("Document"));
	}

	private static Resource existing(Resource resource) {
		if (resource == null) {
			throw new NotFoundException("Document file");
		}
		return resource;
	}

	private static byte[] bytesOf(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static String sha256Hex(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static String sha256Hex(String value) {
		return sha256Hex(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	private static String likePattern(String query) {
		return "%" + query.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
	}

	private static void afterCommit(Runnable action) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				action.run();
			}
		});
	}

	private static void afterRollback(Runnable action) {
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status == STATUS_ROLLED_BACK) {
					action.run();
				}
			}
		});
	}

}
