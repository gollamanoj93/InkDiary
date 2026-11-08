package com.inkday.api.config;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects request bodies larger than the configured limit (413), and bodies sent without a
 * declared length, so a client cannot make the server buffer arbitrarily large JSON.
 */
class RequestSizeLimitFilter extends OncePerRequestFilter {

	/** The only route that accepts large bodies: scanned document uploads. */
	private static final String UPLOAD_PATH = "/api/documents";

	private final long maxBytes;

	private final long maxUploadBytes;

	RequestSizeLimitFilter(long maxBytes, long maxUploadBytes) {
		this.maxBytes = maxBytes;
		this.maxUploadBytes = maxUploadBytes;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		long length = request.getContentLengthLong();
		boolean hasBody = length > 0 || request.getHeader("Transfer-Encoding") != null;
		boolean isUpload = "POST".equals(request.getMethod()) && UPLOAD_PATH.equals(request.getRequestURI());
		long limit = isUpload ? this.maxUploadBytes : this.maxBytes;
		if (hasBody && (length < 0 || length > limit)) {
			response.setStatus(HttpStatus.CONTENT_TOO_LARGE.value());
			response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
			response.getWriter().write("""
					{"type":"about:blank","title":"Content Too Large","status":413,\
					"detail":"The request body is too large."}""");
			return;
		}
		chain.doFilter(request, response);
	}

}
