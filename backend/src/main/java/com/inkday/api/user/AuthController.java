package com.inkday.api.user;

import com.inkday.api.user.AuthDtos.LoginRequest;
import com.inkday.api.user.AuthDtos.RegisterRequest;
import com.inkday.api.user.AuthDtos.UserResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-up, sign-in and the current user. Sign-out is handled by Spring Security at
 * POST /api/auth/logout.
 */
@RestController
@RequestMapping("/api")
class AuthController {

	private static final Logger log = LoggerFactory.getLogger(AuthController.class);

	private final AuthService authService;

	private final AuthenticationManager authenticationManager;

	private final SessionAuthenticationStrategy sessionStrategy;

	private final SecurityContextRepository contextRepository;

	private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

	AuthController(AuthService authService, AuthenticationManager authenticationManager,
			SessionAuthenticationStrategy sessionStrategy, SecurityContextRepository contextRepository) {
		this.authService = authService;
		this.authenticationManager = authenticationManager;
		this.sessionStrategy = sessionStrategy;
		this.contextRepository = contextRepository;
	}

	/** Lets the app pick up the XSRF-TOKEN cookie before its first sign-in or sign-up. */
	@GetMapping("/auth/csrf")
	ResponseEntity<Void> csrf() {
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/auth/register")
	@ResponseStatus(HttpStatus.CREATED)
	UserResponse register(@Valid @RequestBody RegisterRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		AppUser user = this.authService.register(body);
		signIn(AuthService.normalizeEmail(body.email()), body.password(), request, response);
		return UserResponse.from(user);
	}

	@PostMapping("/auth/login")
	UserResponse login(@Valid @RequestBody LoginRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		AppUserPrincipal principal = signIn(AuthService.normalizeEmail(body.email()), body.password(), request, response);
		return UserResponse.from(this.authService.get(principal.id()));
	}

	@GetMapping("/auth/me")
	UserResponse me(@AuthenticationPrincipal AppUserPrincipal me) {
		return UserResponse.from(this.authService.get(me.id()));
	}

	/** Removes every entry and contact, including the examples added at sign-up. */
	@DeleteMapping("/account/data")
	UserResponse clearData(@AuthenticationPrincipal AppUserPrincipal me) {
		return UserResponse.from(this.authService.clearAllData(me.id()));
	}

	private AppUserPrincipal signIn(String email, String password, HttpServletRequest request,
			HttpServletResponse response) {
		Authentication authentication;
		try {
			authentication = this.authenticationManager
				.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email, password));
		}
		catch (BadCredentialsException ex) {
			log.info("Failed sign-in from {}", request.getRemoteAddr());
			throw ex;
		}
		// New session id and CSRF token, then store the authenticated context in the session.
		this.sessionStrategy.onAuthentication(authentication, request, response);
		SecurityContext context = this.contextHolder.createEmptyContext();
		context.setAuthentication(authentication);
		this.contextHolder.setContext(context);
		this.contextRepository.saveContext(context, request, response);
		return (AppUserPrincipal) authentication.getPrincipal();
	}

}
