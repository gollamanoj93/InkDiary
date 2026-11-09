package com.inkday.api.document;

import java.util.UUID;

import com.azure.core.util.BinaryData;
import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import com.azure.storage.blob.models.BlobHttpHeaders;
import com.azure.storage.blob.models.BlobItem;
import com.azure.storage.blob.models.BlobStorageException;
import com.azure.storage.blob.models.ListBlobsOptions;
import com.azure.storage.blob.options.BlobParallelUploadOptions;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

/**
 * Keeps document files in a private Azure Blob Storage container, as blobs named
 * {@code <ownerId>/<documentId>.<kind>}. Signs in with {@link DefaultAzureCredentialBuilder}: on App
 * Service that's the app's managed identity, so there are no storage keys to store or leak. Locally
 * it falls back to your {@code az login}.
 */
class AzureBlobDocumentStorage implements DocumentStorage {

	private static final Logger log = LoggerFactory.getLogger(AzureBlobDocumentStorage.class);

	private final BlobContainerClient container;

	AzureBlobDocumentStorage(String endpoint, String containerName) {
		if (endpoint == null || endpoint.isBlank()) {
			throw new IllegalStateException("inkday.storage.blob-endpoint (INKDAY_BLOB_ENDPOINT) must be set when inkday.storage.type=azure");
		}
		this.container = new BlobServiceClientBuilder()
			.endpoint(endpoint)
			.credential(new DefaultAzureCredentialBuilder().build())
			.buildClient()
			.getBlobContainerClient(containerName);
	}

	AzureBlobDocumentStorage(BlobContainerClient container) {
		this.container = container;
	}

	@Override
	public void write(UUID ownerId, UUID documentId, Kind kind, byte[] bytes) {
		BlobParallelUploadOptions options = new BlobParallelUploadOptions(BinaryData.fromBytes(bytes))
			.setHeaders(new BlobHttpHeaders().setContentType("application/octet-stream"));
		blob(ownerId, documentId, kind).uploadWithResponse(options, null, null);
	}

	@Override
	public Resource read(UUID ownerId, UUID documentId, Kind kind) {
		try {
			return new ByteArrayResource(blob(ownerId, documentId, kind).downloadContent().toBytes());
		}
		catch (BlobStorageException ex) {
			if (ex.getStatusCode() == 404) {
				return null;
			}
			throw ex;
		}
	}

	@Override
	public void delete(UUID ownerId, UUID documentId) {
		for (Kind kind : Kind.values()) {
			try {
				blob(ownerId, documentId, kind).deleteIfExists();
			}
			catch (RuntimeException ex) {
				log.warn("Could not delete {} of document {}", kind, documentId, ex);
			}
		}
	}

	@Override
	public void deleteAll(UUID ownerId) {
		ListBlobsOptions options = new ListBlobsOptions().setPrefix(ownerId + "/");
		for (BlobItem item : this.container.listBlobs(options, null)) {
			try {
				this.container.getBlobClient(item.getName()).deleteIfExists();
			}
			catch (RuntimeException ex) {
				log.warn("Could not delete blob {}", item.getName(), ex);
			}
		}
	}

	private BlobClient blob(UUID ownerId, UUID documentId, Kind kind) {
		return this.container.getBlobClient(DocumentStorage.name(ownerId, documentId, kind));
	}

}
