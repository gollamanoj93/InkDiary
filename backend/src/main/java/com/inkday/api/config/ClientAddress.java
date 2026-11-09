package com.inkday.api.config;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The address a request really came from, for rate limiting and logs.
 *
 * <p>Behind a proxy such as Azure App Service, the TCP peer is the proxy. The proxy appends the real
 * client address to a header (usually X-Forwarded-For). Clients can send that header themselves, so
 * only the <em>last</em> entry is trusted: it's the one the proxy added. Ports (App Service sends
 * {@code 203.0.113.7:51234}) are dropped so each client counts once.
 */
public final class ClientAddress {

	private ClientAddress() {
	}

	public static String of(HttpServletRequest request, String header) {
		if (header != null && !header.isBlank()) {
			String value = request.getHeader(header);
			if (value != null && !value.isBlank()) {
				String last = value.substring(value.lastIndexOf(',') + 1).strip();
				if (!last.isEmpty()) {
					return withoutPort(last);
				}
			}
		}
		return withoutPort(request.getRemoteAddr());
	}

	static String withoutPort(String address) {
		if (address == null) {
			return "unknown";
		}
		if (address.startsWith("[")) { // [2001:db8::1]:443
			int end = address.indexOf(']');
			return end > 0 ? address.substring(1, end) : address;
		}
		int colon = address.indexOf(':');
		// Exactly one colon: IPv4 with a port. More than one: a bare IPv6 address.
		if (colon > 0 && colon == address.lastIndexOf(':')) {
			return address.substring(0, colon);
		}
		return address;
	}

}
