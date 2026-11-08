package com.inkday.api.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import com.inkday.api.config.InkdayProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Keeps document files on disk under {@code <documentsDir>/<ownerId>/<documentId>.<kind>}. Paths are
 * built only from UUIDs, so no user input ever reaches the file system. Files are written to a
 * temporary name first and then moved into place, so a crash never leaves a half-written file.
 */
@Component
class DocumentStorage {

	enum Kind {

		FILE("bin"), THUMBNAIL("thumb");

		private final String suffix;

		Kind(String suffix) {
			this.suffix = suffix;
		}

	}

	private static final Logger log = LoggerFactory.getLogger(DocumentStorage.class);

	private final Path root;

	DocumentStorage(InkdayProperties properties) throws IOException {
		this.root = properties.storage().documentsDir().toAbsolutePath().normalize();
		Files.createDirectories(this.root);
	}

	void write(UUID ownerId, UUID documentId, Kind kind, byte[] bytes) {
		Path target = path(ownerId, documentId, kind);
		try {
			Files.createDirectories(target.getParent());
			Path temp = Files.createTempFile(target.getParent(), documentId.toString(), ".tmp");
			Files.write(temp, bytes);
			Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not store document file", ex);
		}
	}

	Resource read(UUID ownerId, UUID documentId, Kind kind) {
		Path path = path(ownerId, documentId, kind);
		return Files.isRegularFile(path) ? new FileSystemResource(path) : null;
	}

	void delete(UUID ownerId, UUID documentId) {
		for (Kind kind : Kind.values()) {
			try {
				Files.deleteIfExists(path(ownerId, documentId, kind));
			}
			catch (IOException ex) {
				log.warn("Could not delete {} of document {}", kind, documentId, ex);
			}
		}
	}

	private Path path(UUID ownerId, UUID documentId, Kind kind) {
		Path path = this.root.resolve(ownerId.toString()).resolve(documentId + "." + kind.suffix).normalize();
		if (!path.startsWith(this.root)) {
			throw new IllegalStateException("Document path escaped the storage folder");
		}
		return path;
	}

}
