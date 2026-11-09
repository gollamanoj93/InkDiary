package com.inkday.api;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.inkday.api.mail.MailSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Password reset, email confirmation, export and account deletion. */
@Import(AccountApiTests.RecordingMail.class)
class AccountApiTests extends ApiTestSupport {

	private static final Pattern LINK_TOKEN = Pattern.compile("token=([A-Za-z0-9_-]{43})");

	private static final String PASSWORD = "correct horse battery";

	@Autowired
	private RecordingMailSender mail;

	@BeforeEach
	void clearMail() {
		this.mail.sent.clear();
	}

	@Test
	void forgottenPasswordsCanBeResetOnceByEmailLink() throws Exception {
		String email = newEmail();
		register(email);
		this.mail.sent.clear();

		// Unknown addresses get the same answer and no email.
		this.mvc.perform(json(post("/api/auth/password-reset"), "{\"email\":\"nobody-%s@example.com\"}".formatted(UUID.randomUUID())))
			.andExpect(status().isAccepted());
		assertThat(this.mail.sent).isEmpty();

		this.mvc.perform(json(post("/api/auth/password-reset"), "{\"email\":\"%s\"}".formatted(email.toUpperCase())))
			.andExpect(status().isAccepted());
		String token = tokenFrom(this.mail.only(email, "Reset your Inkfold password"));

		this.mvc.perform(json(post("/api/auth/password-reset/confirm"),
				"{\"token\":\"%s\",\"newPassword\":\"a brand new passphrase\"}".formatted(token)))
			.andExpect(status().isNoContent());

		pickClientIp(); // a fresh address: the auth endpoints allow 5 attempts per client in tests
		this.mvc.perform(json(post("/api/auth/login"), login(email, PASSWORD)).with(csrf())).andExpect(status().isUnauthorized());
		this.mvc.perform(json(post("/api/auth/login"), login(email, "a brand new passphrase")).with(csrf()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.emailVerified").value(true));
		// The link works once.
		this.mvc.perform(json(post("/api/auth/password-reset/confirm"),
				"{\"token\":\"%s\",\"newPassword\":\"yet another passphrase\"}".formatted(token)))
			.andExpect(status().isBadRequest());
		this.mvc.perform(json(post("/api/auth/password-reset/confirm"),
				"{\"token\":\"%s\",\"newPassword\":\"yet another passphrase\"}".formatted("x".repeat(43))))
			.andExpect(status().isBadRequest());
	}

	@Test
	void newAccountsConfirmTheirEmailAddress() throws Exception {
		String email = newEmail();
		MockHttpSession session = register(email);
		this.mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.emailVerified").value(false));
		String token = tokenFrom(this.mail.only(email, "Confirm your email for Inkfold"));

		// Resending right away is refused, so the button can't be used to spam an inbox.
		this.mvc.perform(post("/api/account/verify-email/resend").session(session).with(csrf()).with(fromClient()))
			.andExpect(status().isBadRequest());

		this.mvc.perform(json(post("/api/auth/verify-email"), "{\"token\":\"%s\"}".formatted(token)))
			.andExpect(status().isNoContent());
		this.mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.emailVerified").value(true));
	}

	@Test
	void everythingInTheAccountCanBeExported() throws Exception {
		MockHttpSession session = register(newEmail());
		MvcResult started = this.mvc.perform(get("/api/account/export").session(session))
			.andExpect(request().asyncStarted())
			.andReturn();
		byte[] zip = this.mvc.perform(asyncDispatch(started))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "application/zip"))
			.andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment; filename=\"inkfold-export-")))
			.andReturn()
			.getResponse()
			.getContentAsByteArray();

		Map<String, String> files = unzip(zip);
		assertThat(files).containsKey("inkfold-export.json");
		String json = files.get("inkfold-export.json");
		assertThat(json).contains("\"format\" : \"inkfold-export-1\"", "\"todos\"", "\"memories\"", "\"contacts\"");
		assertThat(json).doesNotContain("owner_id", "password");
	}

	@Test
	void accountsCanBeDeletedWithTheirPassword() throws Exception {
		String email = newEmail();
		MockHttpSession session = register(email);

		this.mvc.perform(json(post("/api/account/delete"), "{\"password\":\"not my password\"}").session(session).with(csrf()))
			.andExpect(status().isBadRequest());
		this.mvc.perform(json(post("/api/account/delete"), "{\"password\":\"%s\"}".formatted(PASSWORD)).session(session))
			.andExpect(status().isForbidden()); // CSRF token still required

		this.mvc.perform(json(post("/api/account/delete"), "{\"password\":\"%s\"}".formatted(PASSWORD)).session(session).with(csrf()))
			.andExpect(status().isNoContent());

		this.mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
		pickClientIp(); // a fresh address: the auth endpoints allow 5 attempts per client in tests
		this.mvc.perform(json(post("/api/auth/login"), login(email, PASSWORD)).with(csrf())).andExpect(status().isUnauthorized());
		// The address can be used again.
		register(email);
	}

	// --- Helpers ---

	private MockHttpSession register(String email) throws Exception {
		return (MockHttpSession) this.mvc.perform(json(post("/api/auth/register"), """
				{"email":"%s","password":"%s","displayName":"Test User"}""".formatted(email, PASSWORD)).with(csrf()))
			.andExpect(status().isCreated())
			.andReturn()
			.getRequest()
			.getSession(false);
	}

	private static String newEmail() {
		return "account-" + UUID.randomUUID() + "@example.com";
	}

	private static String login(String email, String password) {
		return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
	}

	private static String tokenFrom(String body) {
		Matcher matcher = LINK_TOKEN.matcher(body);
		assertThat(matcher.find()).as("link in email").isTrue();
		return matcher.group(1);
	}

	private static Map<String, String> unzip(byte[] zip) throws Exception {
		Map<String, String> files = new HashMap<>();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				files.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
		return files;
	}

	record Email(String to, String subject, String body) {
	}

	static class RecordingMailSender implements MailSender {

		final List<Email> sent = new CopyOnWriteArrayList<>();

		@Override
		public void send(String to, String subject, String plainText) {
			this.sent.add(new Email(to, subject, plainText));
		}

		String only(String to, String subject) {
			List<Email> matching = new ArrayList<>(this.sent.stream()
				.filter(email -> email.to().equals(to) && email.subject().equals(subject))
				.toList());
			assertThat(matching).hasSize(1);
			return matching.getFirst().body();
		}

	}

	@TestConfiguration
	static class RecordingMail {

		@Bean
		@Primary
		RecordingMailSender recordingMailSender() {
			return new RecordingMailSender();
		}

	}

}
