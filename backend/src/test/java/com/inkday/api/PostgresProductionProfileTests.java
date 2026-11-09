package com.inkday.api;

import java.io.IOException;
import java.time.LocalDate;
import java.util.UUID;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The production profile against a real PostgreSQL 17 (embedded, no Docker needed): the Flyway
 * migrations run on PostgreSQL, web sign-ins are stored in the database by Spring Session, the
 * XSRF cookie carries the shared domain, and the client address comes from X-Forwarded-For.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class PostgresProductionProfileTests {

	private static final EmbeddedPostgres POSTGRES = start();

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	private static EmbeddedPostgres start() {
		try {
			return EmbeddedPostgres.start();
		}
		catch (IOException ex) {
			throw new IllegalStateException("Could not start embedded PostgreSQL", ex);
		}
	}

	@DynamicPropertySource
	static void productionLikeSettings(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
		registry.add("spring.datasource.username", () -> "postgres");
		registry.add("spring.datasource.password", () -> "postgres");
		registry.add("inkday.storage.type", () -> "local");
		registry.add("inkday.storage.documents-dir", () -> "target/test-documents-pg");
		registry.add("inkday.mail.type", () -> "log");
		registry.add("inkday.security.cookie-domain", () -> "inkfold.test");
	}

	@AfterAll
	static void stop() throws IOException {
		POSTGRES.close();
	}

	@Test
	void migrationsRunOnPostgres() {
		Integer tables = this.jdbc.queryForObject("""
				SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'
				AND table_name IN ('app_users', 'todos', 'contacts', 'documents', 'document_shares',
				                   'device_sessions', 'spring_session', 'spring_session_attributes')""", Integer.class);
		assertThat(tables).isEqualTo(8);
	}

	@Test
	void webSignInIsStoredInTheDatabaseAndWorksWithItsCookie() throws Exception {
		String email = "pg-" + UUID.randomUUID() + "@example.com";
		MvcResult signUp = this.mvc.perform(post("/api/auth/register").with(csrf())
				.header("X-Forwarded-For", "198.51.100.7:50123")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"email":"%s","password":"correct horse battery","displayName":"PG User"}""".formatted(email)))
			.andExpect(status().isCreated())
			.andReturn();

		Cookie session = signUp.getResponse().getCookie("INKDAY_SESSION");
		assertThat(session).as("session cookie").isNotNull();
		assertThat(session.getSecure()).isTrue();
		assertThat(session.isHttpOnly()).isTrue();
		assertThat(this.jdbc.queryForObject("SELECT count(*) FROM spring_session WHERE principal_name = ?",
				Integer.class, email)).isEqualTo(1);

		this.mvc.perform(get("/api/auth/me").cookie(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email));
		this.mvc.perform(get("/api/diary/" + LocalDate.now()).cookie(session)).andExpect(status().isOk());
		this.mvc.perform(get("/api/contacts").cookie(session)).andExpect(status().isOk());

		// Deleting the account removes its rows (ON DELETE CASCADE) and its stored web sign-ins.
		this.mvc.perform(post("/api/account/delete").cookie(session).with(csrf())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"password\":\"correct horse battery\"}"))
			.andExpect(status().isNoContent());
		assertThat(this.jdbc.queryForObject("SELECT count(*) FROM app_users WHERE email = ?", Integer.class, email)).isZero();
		assertThat(this.jdbc.queryForObject("SELECT count(*) FROM spring_session WHERE principal_name = ?",
				Integer.class, email)).isZero();
		this.mvc.perform(get("/api/auth/me").cookie(session)).andExpect(status().isUnauthorized());
	}

	@Test
	void csrfCookieIsSharedWithTheWebsiteDomain() throws Exception {
		Cookie xsrf = this.mvc.perform(get("/api/auth/csrf"))
			.andExpect(status().isNoContent())
			.andReturn()
			.getResponse()
			.getCookie("XSRF-TOKEN");
		assertThat(xsrf).isNotNull();
		assertThat(xsrf.getDomain()).isEqualTo("inkfold.test");
		assertThat(xsrf.isHttpOnly()).isFalse();
	}

}
