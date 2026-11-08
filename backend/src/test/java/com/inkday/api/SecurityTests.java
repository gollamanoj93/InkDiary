package com.inkday.api;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpSession;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SecurityTests extends ApiTestSupport {

	@Test
	void apiRequiresSignIn() throws Exception {
		this.mvc.perform(get("/api/contacts")).andExpect(status().isUnauthorized());
		this.mvc.perform(get("/api/diary").param("from", "2026-10-01").param("to", "2026-10-31"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void unknownRoutesAreDenied() throws Exception {
		this.mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
		this.mvc.perform(get("/h2-console")).andExpect(status().isUnauthorized());
	}

	@Test
	void stateChangingRequestsNeedCsrfToken() throws Exception {
		MockHttpSession session = signUp();
		this.mvc.perform(json(post("/api/diary/2026-10-26/todos"), "{\"text\":\"No token\"}").session(session))
			.andExpect(status().isForbidden());
		this.mvc.perform(json(post("/api/diary/2026-10-26/todos"), "{\"text\":\"With token\"}").session(session).with(csrf()))
			.andExpect(status().isCreated());
	}

	@Test
	void signInWithWrongPasswordIsRejectedWithoutDetail() throws Exception {
		this.mvc.perform(json(post("/api/auth/login"), """
				{"email":"nobody@example.com","password":"wrong password here"}""").with(csrf()))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.detail").value("Email or password is incorrect."));
	}

	@Test
	void signInAttemptsAreRateLimited() throws Exception {
		String body = """
				{"email":"nobody@example.com","password":"wrong password here"}""";
		for (int i = 0; i < 5; i++) {
			this.mvc.perform(json(post("/api/auth/login"), body).with(csrf())).andExpect(status().isUnauthorized());
		}
		this.mvc.perform(json(post("/api/auth/login"), body).with(csrf()))
			.andExpect(status().isTooManyRequests())
			.andExpect(header().exists(HttpHeaders.RETRY_AFTER));
	}

	@Test
	void weakPasswordsAreRefused() throws Exception {
		this.mvc.perform(json(post("/api/auth/register"), """
				{"email":"short@example.com","password":"short","displayName":"Short"}""").with(csrf()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors.password").exists());
	}

	@Test
	void usersCannotSeeOrChangeEachOthersData() throws Exception {
		MockHttpSession alice = signUp();
		MockHttpSession bob = signUp();
		String contact = this.mvc.perform(json(post("/api/contacts"), """
				{"linkedDate":"2026-10-26","name":"Private Person","purpose":"Secret"}""").session(alice).with(csrf()))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		String id = contact.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

		this.mvc.perform(get("/api/contacts/" + id).session(bob)).andExpect(status().isNotFound());
		this.mvc.perform(delete("/api/contacts/" + id).session(bob).with(csrf())).andExpect(status().isNotFound());
		this.mvc.perform(get("/api/contacts/" + id).session(alice)).andExpect(status().isOk());
	}

	@Test
	void signOutEndsTheSession() throws Exception {
		MockHttpSession session = signUp();
		this.mvc.perform(post("/api/auth/logout").session(session).with(csrf())).andExpect(status().isNoContent());
		this.mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
	}

	@Test
	void corsAllowsTheConfiguredOriginWithCredentials() throws Exception {
		this.mvc.perform(options("/api/contacts")
				.header(HttpHeaders.ORIGIN, "http://localhost:4200")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-xsrf-token"))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"))
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
	}

	@Test
	void corsRejectsOtherOrigins() throws Exception {
		this.mvc.perform(options("/api/contacts")
				.header(HttpHeaders.ORIGIN, "https://evil.example")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE"))
			.andExpect(status().isForbidden())
			.andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
	}

	@Test
	void responsesCarrySecurityHeaders() throws Exception {
		this.mvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(header().string("X-Frame-Options", "DENY"))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"))
			.andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
			.andExpect(header().string("Referrer-Policy", "no-referrer"));
	}

	@Test
	void oversizedBodiesAreRejected() throws Exception {
		String huge = "x".repeat(70_000);
		this.mvc.perform(json(post("/api/auth/login"), "{\"email\":\"" + huge + "\",\"password\":\"x\"}").with(csrf()))
			.andExpect(status().isPayloadTooLarge());
	}

}
