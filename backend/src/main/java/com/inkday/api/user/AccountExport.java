package com.inkday.api.user;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.TemporalAccessor;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.inkday.api.common.NotFoundException;
import com.inkday.api.document.DocumentService;
import com.inkday.api.document.DocumentService.DocumentFile;
import tools.jackson.databind.json.JsonMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * "Export my data": a ZIP with everything in the account, so people can keep a copy or take it
 * elsewhere (required by privacy laws such as GDPR and India's DPDP Act).
 * <ul>
 * <li>{@code inkfold-export.json}: the account, to-dos, activities, memories, contacts and document details.</li>
 * <li>{@code documents/}: each scanned document's file.</li>
 * </ul>
 */
@Component
class AccountExport {

	/** Tables with one owner_id column each, exported as they are stored. */
	private static final List<String> TABLES = List.of("todos", "activities", "memories", "contacts", "documents");

	private static final Logger log = LoggerFactory.getLogger(AccountExport.class);

	private final JdbcTemplate jdbc;

	private final JsonMapper json;

	private final DocumentService documents;

	private final AuthService auth;

	AccountExport(JdbcTemplate jdbc, JsonMapper json, DocumentService documents, AuthService auth) {
		this.jdbc = jdbc;
		this.json = json;
		this.documents = documents;
		this.auth = auth;
	}

	void write(UUID owner, OutputStream out) throws IOException {
		AppUser user = this.auth.get(owner);
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("format", "inkfold-export-1");
		data.put("exportedAt", Instant.now().toString());
		Map<String, Object> account = new LinkedHashMap<>();
		account.put("email", user.getEmail());
		account.put("displayName", user.getDisplayName());
		account.put("createdAt", user.getCreatedAt().toString());
		account.put("emailVerified", user.isEmailVerified());
		data.put("account", account);
		for (String table : TABLES) {
			// The table name comes from the fixed list above, never from the request.
			data.put(table, this.jdbc.queryForList("SELECT * FROM " + table + " WHERE owner_id = ?", owner)
				.stream()
				.map(AccountExport::plain)
				.toList());
		}

		try (ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.putNextEntry(new ZipEntry("inkfold-export.json"));
			zip.write(this.json.writerWithDefaultPrettyPrinter().writeValueAsBytes(data));
			zip.closeEntry();
			for (UUID id : this.documents.documentIds(owner)) {
				DocumentFile file;
				try {
					file = this.documents.file(owner, id);
				}
				catch (NotFoundException ex) {
					log.warn("Document {} has no file; left out of the export", id);
					continue;
				}
				zip.putNextEntry(new ZipEntry("documents/" + fileName(file)));
				try (InputStream in = file.resource().getInputStream()) {
					in.transferTo(zip);
				}
				zip.closeEntry();
			}
		}
	}

	/** Column names in lower case (H2 reports them upper case), owner left out, dates as ISO text. */
	private static Map<String, Object> plain(Map<String, Object> row) {
		Map<String, Object> result = new LinkedHashMap<>();
		row.forEach((column, value) -> {
			String name = column.toLowerCase(Locale.ROOT);
			if (name.equals("owner_id")) {
				return;
			}
			result.put(name, switch (value) {
				case null -> null;
				case Date date -> date.toLocalDate().toString();
				case Timestamp timestamp -> timestamp.toInstant().toString();
				case TemporalAccessor temporal -> temporal.toString();
				case UUID uuid -> uuid.toString();
				default -> value;
			});
		});
		return result;
	}

	private static String fileName(DocumentFile file) {
		String title = file.document().getTitle().replaceAll("[^\\p{L}\\p{N} ._-]", "").strip();
		if (title.isEmpty()) {
			title = "document";
		}
		if (title.length() > 60) {
			title = title.substring(0, 60).strip();
		}
		return title + " (" + file.document().getId().toString().substring(0, 8) + ")" + file.document().getFormat().extension();
	}

}
