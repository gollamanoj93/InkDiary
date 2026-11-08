package com.inkday.api;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentApiTests extends ApiTestSupport {

	/** Enough of a PNG for the signature check. */
	private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R' };

	private static final byte[] PDF = "%PDF-1.4\n1 0 obj <<>> endobj\ntrailer <<>>\n%%EOF".getBytes(StandardCharsets.US_ASCII);

	private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F' };

	private MockMultipartHttpServletRequestBuilder upload(byte[] file, String metadata) {
		MockMultipartHttpServletRequestBuilder request = multipart("/api/documents");
		request.file(new MockMultipartFile("file", "scan", "application/octet-stream", file));
		request.file(new MockMultipartFile("metadata", "", MediaType.APPLICATION_JSON_VALUE, metadata.getBytes(StandardCharsets.UTF_8)));
		request.with(fromClient());
		return request;
	}

	private String uploadPdf(MockHttpSession session, String linkedDate) throws Exception {
		String date = linkedDate == null ? "null" : "\"" + linkedDate + "\"";
		String body = this.mvc.perform(upload(PDF, """
				{"title":"Electricity bill / October","format":"pdf","pageCount":2,"linkedDate":%s}""".formatted(date))
				.file(new MockMultipartFile("thumbnail", "thumb.jpg", "image/jpeg", JPEG))
				.session(session).with(csrf()))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		return body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
	}

	@Test
	void uploadListDownloadAndDelete() throws Exception {
		MockHttpSession session = signUp();
		String id = uploadPdf(session, "2030-01-07");

		this.mvc.perform(get("/api/documents/" + id).session(session))
			.andExpect(jsonPath("$.format").value("pdf"))
			.andExpect(jsonPath("$.pageCount").value(2))
			.andExpect(jsonPath("$.linkedDate").value("2030-01-07"))
			.andExpect(jsonPath("$.hasThumbnail").value(true));
		this.mvc.perform(get("/api/documents").param("linkedDate", "2030-01-07").session(session))
			.andExpect(jsonPath("$", hasSize(1)));
		this.mvc.perform(get("/api/documents").param("q", "electricity").session(session))
			.andExpect(jsonPath("$", hasSize(1)));

		this.mvc.perform(get("/api/documents/" + id + "/file").param("download", "true").session(session))
			.andExpect(status().isOk())
			.andExpect(content().contentType("application/pdf"))
			.andExpect(content().bytes(PDF))
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment")))
			// "/" in the title is replaced, so the name can't point at another folder.
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("Electricity bill _ October.pdf")));
		this.mvc.perform(get("/api/documents/" + id + "/thumbnail").session(session))
			.andExpect(status().isOk())
			.andExpect(content().bytes(JPEG));

		this.mvc.perform(delete("/api/documents/" + id).session(session).with(csrf())).andExpect(status().isNoContent());
		this.mvc.perform(get("/api/documents/" + id + "/file").session(session)).andExpect(status().isNotFound());
	}

	@Test
	void imagesCanBeSavedAndUnlinkedFromTheirDate() throws Exception {
		MockHttpSession session = signUp();
		String body = this.mvc.perform(upload(PNG, """
				{"title":"Receipt","format":"png","pageCount":5,"linkedDate":"2030-01-07"}""").session(session).with(csrf()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.pageCount").value(1))
			.andExpect(jsonPath("$.contentType").value("image/png"))
			.andReturn().getResponse().getContentAsString();
		String id = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

		this.mvc.perform(json(put("/api/documents/" + id), """
				{"title":"Receipt from the pharmacy","linkedDate":null,"notes":"Keep for insurance"}""").session(session).with(csrf()))
			.andExpect(jsonPath("$.linkedDate").doesNotExist())
			.andExpect(jsonPath("$.notes").value("Keep for insurance"));
		this.mvc.perform(get("/api/documents").param("linkedDate", "2030-01-07").session(session))
			.andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void filesMustMatchTheirDeclaredType() throws Exception {
		MockHttpSession session = signUp();
		byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
		this.mvc.perform(upload(html, """
				{"title":"Fake","format":"pdf","pageCount":1}""").session(session).with(csrf()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail").value("The file doesn't look like a PDF."));
		this.mvc.perform(upload(PDF, """
				{"title":"Bad thumbnail","format":"pdf","pageCount":1}""")
				.file(new MockMultipartFile("thumbnail", "t.png", "image/png", html))
				.session(session).with(csrf()))
			.andExpect(status().isBadRequest());
		this.mvc.perform(upload(PDF, """
				{"title":"","format":"tiff","pageCount":0}""").session(session).with(csrf()))
			.andExpect(status().isBadRequest());
	}

	@Test
	void uploadsNeedSignInAndCsrf() throws Exception {
		this.mvc.perform(upload(PDF, """
				{"title":"x","format":"pdf","pageCount":1}""").with(csrf()))
			.andExpect(status().isUnauthorized());
		MockHttpSession session = signUp();
		this.mvc.perform(upload(PDF, """
				{"title":"x","format":"pdf","pageCount":1}""").session(session))
			.andExpect(status().isForbidden());
	}

	@Test
	void otherUsersCannotReachTheDocument() throws Exception {
		MockHttpSession alice = signUp();
		MockHttpSession bob = signUp();
		String id = uploadPdf(alice, null);

		this.mvc.perform(get("/api/documents/" + id).session(bob)).andExpect(status().isNotFound());
		this.mvc.perform(get("/api/documents/" + id + "/file").session(bob)).andExpect(status().isNotFound());
		this.mvc.perform(json(post("/api/documents/" + id + "/shares"), "{\"expiresIn\":\"1d\"}").session(bob).with(csrf()))
			.andExpect(status().isNotFound());
		this.mvc.perform(delete("/api/documents/" + id).session(bob).with(csrf())).andExpect(status().isNotFound());
		this.mvc.perform(get("/api/documents").session(bob)).andExpect(jsonPath("$", hasSize(0)));
	}

	@Test
	void shareLinksWorkWithoutSignInUntilRevoked() throws Exception {
		MockHttpSession session = signUp();
		String id = uploadPdf(session, null);
		String created = this.mvc.perform(json(post("/api/documents/" + id + "/shares"), "{\"expiresIn\":\"1h\"}")
				.session(session).with(csrf()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.url").value(containsString("/api/shared/")))
			.andReturn().getResponse().getContentAsString();
		String url = created.replaceAll(".*\"url\":\"([^\"]+)\".*", "$1");
		String shareId = created.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
		String path = url.substring(url.indexOf("/api/shared/"));

		// No session: the token alone grants access, as a download only.
		this.mvc.perform(get(path))
			.andExpect(status().isOk())
			.andExpect(content().bytes(PDF))
			.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment")))
			.andExpect(header().string("X-Robots-Tag", "noindex, nofollow"))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
		this.mvc.perform(get("/api/documents/" + id + "/shares").session(session))
			.andExpect(jsonPath("$", hasSize(1)))
			.andExpect(jsonPath("$[0].url").doesNotExist());

		this.mvc.perform(delete("/api/documents/" + id + "/shares/" + shareId).session(session).with(csrf()))
			.andExpect(status().isNoContent());
		this.mvc.perform(get(path)).andExpect(status().isNotFound());
	}

	@Test
	void guessedShareTokensAreRejected() throws Exception {
		char[] fake = new char[43];
		Arrays.fill(fake, 'A');
		this.mvc.perform(get("/api/shared/" + new String(fake))).andExpect(status().isNotFound());
		// Encoded path separators are refused by Spring Security's firewall before reaching the API.
		this.mvc.perform(get("/api/shared/..%2F..%2Fetc")).andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/shared/short")).andExpect(status().isNotFound());
	}

}
