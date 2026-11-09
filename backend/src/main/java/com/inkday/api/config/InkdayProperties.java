package com.inkday.api.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Settings under {@code inkday.*} in application.properties. */
@ConfigurationProperties("inkday")
public record InkdayProperties(@DefaultValue Cors cors, @DefaultValue Security security, @DefaultValue Storage storage,
		@DefaultValue Links links, @DefaultValue Mail mail) {

	/** Browser origins allowed to call the API with credentials (cookies). Never "*". */
	public record Cors(@DefaultValue("http://localhost:4200") List<String> allowedOrigins) {
	}

	/**
	 * @param cookieDomain domain for the XSRF-TOKEN cookie, e.g. {@code inkfold.app}, so the website on
	 * app.inkfold.app can read the token the API on api.inkfold.app sets. Empty: the API's own host only.
	 * @param clientIpHeader header holding the client address when the API runs behind a proxy (e.g.
	 * {@code X-Forwarded-For}). The last entry is used: it's the one the proxy added, which clients can't fake.
	 * Empty: the TCP peer address.
	 */
	public record Security(
			@DefaultValue("false") boolean secureCookies,
			@DefaultValue("") String cookieDomain,
			@DefaultValue("") String clientIpHeader,
			@DefaultValue("10") int authAttempts,
			@DefaultValue("5m") Duration authWindow,
			@DefaultValue("65536") long maxRequestBytes,
			@DefaultValue("20971520") long maxUploadBytes) {
	}

	/**
	 * Where scanned documents are kept. Files are named by id only, never by user input.
	 * @param type {@code local} (a folder, for development) or {@code azure} (Blob Storage)
	 * @param blobEndpoint e.g. {@code https://inkfoldfiles.blob.core.windows.net}
	 */
	public record Storage(
			@DefaultValue("local") String type,
			@DefaultValue("./data/documents") Path documentsDir,
			@DefaultValue("") String blobEndpoint,
			@DefaultValue("documents") String blobContainer) {
	}

	/**
	 * Public addresses used in links the API hands out.
	 * @param apiUrl the API's public address, e.g. {@code https://api.inkfold.app}; empty: taken from the request
	 * @param webUrl the website's address, for links in emails, e.g. {@code https://app.inkfold.app}
	 */
	public record Links(@DefaultValue("") String apiUrl, @DefaultValue("http://localhost:4200") String webUrl) {
	}

	/**
	 * Outgoing email (password reset and address verification).
	 * @param type {@code log} (written to the log, for development) or {@code azure} (Azure Communication Services)
	 * @param endpoint the Communication Services endpoint, e.g. {@code https://inkfold-mail.india.communication.azure.com}
	 * @param from sender address on a verified domain, e.g. {@code no-reply@inkfold.app}
	 */
	public record Mail(@DefaultValue("log") String type, @DefaultValue("") String endpoint,
			@DefaultValue("no-reply@localhost") String from) {
	}

}
