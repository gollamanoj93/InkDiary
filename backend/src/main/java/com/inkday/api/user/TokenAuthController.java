package com.inkday.api.user;

import java.time.Instant;

import com.inkday.api.user.AuthDtos.LoginRequest;
import com.inkday.api.user.AuthDtos.RegisterRequest;
import com.inkday.api.user.AuthDtos.UserResponse;
import com.inkday.api.user.TokenService.Refreshed;
import com.inkday.api.user.TokenService.TokenPair;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Token sign-in for the phone apps. Same accounts and rules as the cookie sign-in used by the
 * website; the difference is that the app keeps the tokens in the phone's secure storage and
 * sends the access token in the Authorization header.
 */
@RestController
@RequestMapping("/api/auth/token")
class TokenAuthController {

	private static final Logger log = LoggerFactory.getLogger(TokenAuthController.class);

	private final AuthService authService;

	private final AuthenticationManager authenticationManager;

	private final TokenService tokens;

	TokenAuthController(AuthService authService, AuthenticationManager authenticationManager, TokenService tokens) {
		this.authService = authService;
		this.authenticationManager = authenticationManager;
		this.tokens = tokens;
	}

	record TokenLoginRequest(@Valid LoginRequest credentials, @Size(max = 80) String deviceName) {
	}

	record TokenRegisterRequest(@Valid RegisterRequest account, @Size(max = 80) String deviceName) {
	}

	record RefreshRequest(@NotBlank @Size(max = 100) String refreshToken) {

		@Override
		public String toString() {
			return "RefreshRequest[]";
		}
	}

	record TokenResponse(String accessToken, Instant accessTokenExpiresAt, String refreshToken,
			Instant refreshTokenExpiresAt, UserResponse user) {

		static TokenResponse of(TokenPair pair, AppUser user) {
			return new TokenResponse(pair.accessToken(), pair.accessTokenExpiresAt(), pair.refreshToken(),
					pair.refreshTokenExpiresAt(), UserResponse.from(user));
		}

		@Override
		public String toString() {
			return "TokenResponse[user=" + this.user.id() + "]";
		}
	}

	@PostMapping("/login")
	TokenResponse login(@Valid @RequestBody TokenLoginRequest body, HttpServletRequest request) {
		Authentication authentication;
		try {
			authentication = this.authenticationManager.authenticate(UsernamePasswordAuthenticationToken
				.unauthenticated(AuthService.normalizeEmail(body.credentials().email()), body.credentials().password()));
		}
		catch (BadCredentialsException ex) {
			log.info("Failed app sign-in from {}", request.getRemoteAddr());
			throw ex;
		}
		AppUser user = this.authService.get(((AppUserPrincipal) authentication.getPrincipal()).id());
		return TokenResponse.of(this.tokens.issue(user, body.deviceName()), user);
	}

	@PostMapping("/register")
	@ResponseStatus(HttpStatus.CREATED)
	TokenResponse register(@Valid @RequestBody TokenRegisterRequest body) {
		AppUser user = this.authService.register(body.account());
		return TokenResponse.of(this.tokens.issue(user, body.deviceName()), user);
	}

	@PostMapping("/refresh")
	TokenResponse refresh(@Valid @RequestBody RefreshRequest body) {
		Refreshed refreshed = this.tokens.refresh(body.refreshToken());
		return TokenResponse.of(refreshed.tokens(), refreshed.user());
	}

	/** Signs this device out. Needs the current access token. */
	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void logout(HttpServletRequest request) {
		if (BearerTokenFilter.hasBearerToken(request)) {
			this.tokens.revoke(request.getHeader(HttpHeaders.AUTHORIZATION).substring("Bearer ".length()).strip());
		}
	}

}
