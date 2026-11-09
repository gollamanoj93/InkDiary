package com.inkday.api.document;

import java.util.UUID;

import org.springframework.core.io.Resource;

/**
 * Where document files live: a local folder during development ({@link LocalDocumentStorage}) or
 * Azure Blob Storage in production ({@link AzureBlobDocumentStorage}). Chosen by
 * {@code inkday.storage.type}. Files are named only from UUIDs, never from user input.
 */
interface DocumentStorage {

	enum Kind {

		FILE("bin"), THUMBNAIL("thumb");

		final String suffix;

		Kind(String suffix) {
			this.suffix = suffix;
		}

	}

	void write(UUID ownerId, UUID documentId, Kind kind, byte[] bytes);

	/** The file, or null if it doesn't exist. */
	Resource read(UUID ownerId, UUID documentId, Kind kind);

	/** Removes a document's file and preview. Missing files are ignored. */
	void delete(UUID ownerId, UUID documentId);

	/** Removes every file of an account (used when the account is deleted). */
	void deleteAll(UUID ownerId);

	/** The relative name of a file: {@code <ownerId>/<documentId>.<suffix>}. */
	static String name(UUID ownerId, UUID documentId, Kind kind) {
		return ownerId + "/" + documentId + "." + kind.suffix;
	}

}
