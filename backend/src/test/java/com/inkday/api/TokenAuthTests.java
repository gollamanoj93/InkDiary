package com.inkday.api;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The phone apps' token sign-in: no cookies, no CSRF token, short-lived access tokens with rotation. */
class TokenAuthTests extends ApiTestSupport {

	/** A response body with a {@code get(field)} helper for top-level string fields. */
	private record Body(String raw) {

		String get(String field) {
			java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + field + "\":\"([^\"]+)\"").matcher(this.raw);
			if (!m.find()) {
				throw new AssertionError("No " + field + " in " + this.raw);
			}
			return m.group(1);
		}
	}

	private Body body(ResultActions result) throws Exception {
		return new Body(result.andReturn().getResponse().getContentAsString());
	}

	private Body registerApp() throws Exception {
		return body(this.mvc.perform(json(post("/api/auth/token/register"), """
				{"account":{"email":"app-%s@example.com","password":"correct horse battery","displayName":"App User","sampleData":false},
				 "deviceName":"Pixel 9"}""".formatted(UUID.randomUUID())))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.accessToken").exists())
			.andExpect(jsonPath("$.refreshToken").exists())
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE.replace("XSRF", "INKDAY_SESSION"))));
	}

	@Test
	void appsSignInWithTokensAndNeedNoCsrfToken() throws Exception {
		String access = registerApp().get("accessToken");
		this.mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.displayName").value("App User"));
		// A state-changing request works without the CSRF cookie or header.
		this.mvc.perform(json(post("/api/diary/2030-01-07/todos"), "{\"text\":\"From the phone\"}")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
			.andExpect(status().isCreated());
	}

	@Test
	void signInWithPasswordReturnsTokens() throws Exception {
		String email = "phone-" + UUID.randomUUID() + "@example.com";
		this.mvc.perform(json(post("/api/auth/token/register"), """
				{"account":{"email":"%s","password":"correct horse battery","displayName":"Phone"}}""".formatted(email)))
			.andExpect(status().isCreated());
		this.mvc.perform(json(post("/api/auth/token/login"), """
				{"credentials":{"email":"%s","password":"correct horse battery"}}""".formatted(email.toUpperCase())))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.accessToken").exists());
		this.mvc.perform(json(post("/api/auth/token/login"), """
				{"credentials":{"email":"%s","password":"wrong password here"}}""".formatted(email)))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void invalidOrMissingTokensAreRejected() throws Exception {
		this.mvc.perform(get("/api/contacts").header(HttpHeaders.AUTHORIZATION, "Bearer " + "A".repeat(43)))
			.andExpect(status().isUnauthorized())
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")));
		this.mvc.perform(get("/api/contacts").header(HttpHeaders.AUTHORIZATION, "Bearer nonsense"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void refreshRotatesTokensAndReuseRevokesTheSignIn() throws Exception {
		Body first = registerApp();
		String oldRefresh = first.get("refreshToken");

		Body second = body(this.mvc.perform(json(post("/api/auth/token/refresh"), "{\"refreshToken\":\"" + oldRefresh + "\"}"))
			.andExpect(status().isOk()));
		String newAccess = second.get("accessToken");
		String newRefresh = second.get("refreshToken");
		// The old access token stops working once rotated.
		this.mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + first.get("accessToken")))
			.andExpect(status().isUnauthorized());
		this.mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccess))
			.andExpect(status().isOk());

		// Someone replays the old refresh token: rejected, and the whole sign-in is revoked.
		this.mvc.perform(json(post("/api/auth/token/refresh"), "{\"refreshToken\":\"" + oldRefresh + "\"}"))
			.andExpect(status().isUnauthorized());
		this.mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccess))
			.andExpect(status().isUnauthorized());
		this.mvc.perform(json(post("/api/auth/token/refresh"), "{\"refreshToken\":\"" + newRefresh + "\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void logoutRevokesTheDevice() throws Exception {
		Body tokens = registerApp();
		String access = tokens.get("accessToken");
		this.mvc.perform(post("/api/auth/token/logout").with(fromClient()).header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
			.andExpect(status().isNoContent());
		this.mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
			.andExpect(status().isUnauthorized());
		this.mvc.perform(json(post("/api/auth/token/refresh"), "{\"refreshToken\":\"" + tokens.get("refreshToken") + "\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void corsAllowsTheAndroidAppOrigin() throws Exception {
		this.mvc.perform(options("/api/contacts")
				.header(HttpHeaders.ORIGIN, "https://localhost")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization"))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://localhost"));
	}

}
