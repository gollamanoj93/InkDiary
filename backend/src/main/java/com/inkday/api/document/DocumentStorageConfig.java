package com.inkday.api.document;

import java.io.IOException;
import java.util.Locale;

import com.inkday.api.config.InkdayProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks where document files are kept, from {@code inkday.storage.type}. */
@Configuration(proxyBeanMethods = false)
class DocumentStorageConfig {

	@Bean
	DocumentStorage documentStorage(InkdayProperties properties) throws IOException {
		InkdayProperties.Storage storage = properties.storage();
		return switch (storage.type().strip().toLowerCase(Locale.ROOT)) {
			case "local" -> new LocalDocumentStorage(storage.documentsDir());
			case "azure" -> new AzureBlobDocumentStorage(storage.blobEndpoint(), storage.blobContainer());
			default -> throw new IllegalStateException("inkday.storage.type must be 'local' or 'azure', not '" + storage.type() + "'");
		};
	}

}
