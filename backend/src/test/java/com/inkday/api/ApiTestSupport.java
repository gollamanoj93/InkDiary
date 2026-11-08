package com.inkday.api;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Boots the whole app against an in-memory database and signs users up through the real API. */
@SpringBootTest
@AutoConfigureMockMvc
abstract class ApiTestSupport {

	private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

	@Autowired
	protected MockMvc mvc;

	/** Each test gets its own client IP so the sign-in rate limit doesn't leak between tests. */
	protected String clientIp;

	@BeforeEach
	void pickClientIp() {
		int n = NEXT_IP.getAndIncrement();
		this.clientIp = "10.0." + (n / 250) + "." + (n % 250 + 1);
	}

	protected RequestPostProcessor fromClient() {
		return request -> {
			request.setRemoteAddr(this.clientIp);
			return request;
		};
	}

	/** Creates a fresh account and returns its signed-in session. */
	protected MockHttpSession signUp() throws Exception {
		String email = "user-" + UUID.randomUUID() + "@example.com";
		return (MockHttpSession) this.mvc.perform(json(post("/api/auth/register"), """
				{"email":"%s","password":"correct horse battery","displayName":"Test User"}""".formatted(email))
				.with(csrf()))
			.andExpect(status().isCreated())
			.andReturn()
			.getRequest()
			.getSession(false);
	}

	protected MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body).with(fromClient());
	}

}
