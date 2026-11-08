package com.inkday.api.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under {@code inkday.*} in application.properties. */
@ConfigurationProperties("inkday")
public record InkdayProperties(@DefaultValue Cors cors, @DefaultValue Security security, @DefaultValue Storage storage) {

	/** Browser origins allowed to call the API with credentials (cookies). Never "*". */
	public record Cors(@DefaultValue("http://localhost:4200") List<String> allowedOrigins) {
	}

	public record Security(
			@DefaultValue("false") boolean secureCookies,
			@DefaultValue("10") int authAttempts,
			@DefaultValue("5m") Duration authWindow,
			@DefaultValue("65536") long maxRequestBytes,
			@DefaultValue("20971520") long maxUploadBytes) {
	}

	/** Where scanned documents are kept. Files are named by id only, never by user input. */
	public record Storage(@DefaultValue("./data/documents") Path documentsDir) {
	}

}
