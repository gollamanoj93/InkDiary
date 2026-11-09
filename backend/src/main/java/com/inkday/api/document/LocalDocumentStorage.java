package com.inkday.api.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;

/**
 * Keeps document files on disk under {@code <documentsDir>/<ownerId>/<documentId>.<kind>}, for
 * development. Files are written to a temporary name first and then moved into place, so a crash
 * never leaves a half-written file.
 */
class LocalDocumentStorage implements DocumentStorage {

	private static final Logger log = LoggerFactory.getLogger(LocalDocumentStorage.class);

	private final Path root;

	LocalDocumentStorage(Path documentsDir) throws IOException {
		this.root = documentsDir.toAbsolutePath().normalize();
		Files.createDirectories(this.root);
	}

	@Override
	public void write(UUID ownerId, UUID documentId, Kind kind, byte[] bytes) {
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

	@Override
	public Resource read(UUID ownerId, UUID documentId, Kind kind) {
		Path path = path(ownerId, documentId, kind);
		return Files.isRegularFile(path) ? new FileSystemResource(path) : null;
	}

	@Override
	public void delete(UUID ownerId, UUID documentId) {
		for (Kind kind : Kind.values()) {
			try {
				Files.deleteIfExists(path(ownerId, documentId, kind));
			}
			catch (IOException ex) {
				log.warn("Could not delete {} of document {}", kind, documentId, ex);
			}
		}
	}

	@Override
	public void deleteAll(UUID ownerId) {
		Path folder = this.root.resolve(ownerId.toString()).normalize();
		if (!folder.startsWith(this.root) || !Files.isDirectory(folder)) {
			return;
		}
		try (Stream<Path> files = Files.walk(folder)) {
			files.sorted(Comparator.reverseOrder()).forEach(path -> {
				try {
					Files.deleteIfExists(path);
				}
				catch (IOException ex) {
					log.warn("Could not delete {}", path, ex);
				}
			});
		}
		catch (IOException ex) {
			log.warn("Could not delete the documents of account {}", ownerId, ex);
		}
	}

	private Path path(UUID ownerId, UUID documentId, Kind kind) {
		Path path = this.root.resolve(DocumentStorage.name(ownerId, documentId, kind)).normalize();
		if (!path.startsWith(this.root)) {
			throw new IllegalStateException("Document path escaped the storage folder");
		}
		return path;
	}

}
