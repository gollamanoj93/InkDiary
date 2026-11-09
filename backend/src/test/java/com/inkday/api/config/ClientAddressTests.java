package com.inkday.api.config;

import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientAddressTests {

	@Test
	void usesTheLastForwardedEntryWithoutItsPort() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr("169.254.129.3");
		// A client-supplied value first, then the one App Service's front end appended.
		request.addHeader("X-Forwarded-For", "1.2.3.4, 203.0.113.7:51234");
		assertThat(ClientAddress.of(request, "X-Forwarded-For")).isEqualTo("203.0.113.7");
	}

	@Test
	void fallsBackToThePeerAddress() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRemoteAddr("10.0.0.9");
		assertThat(ClientAddress.of(request, "X-Forwarded-For")).isEqualTo("10.0.0.9");
		assertThat(ClientAddress.of(request, "")).isEqualTo("10.0.0.9");
	}

	@Test
	void keepsIpv6Addresses() {
		assertThat(ClientAddress.withoutPort("2001:db8::1")).isEqualTo("2001:db8::1");
		assertThat(ClientAddress.withoutPort("[2001:db8::1]:443")).isEqualTo("2001:db8::1");
	}

}
