package com.inkday.api.config;

import java.time.Duration;
import java.util.List;

import com.inkday.api.user.AppUserDetailsService;
import com.inkday.api.user.BearerTokenFilter;
import com.inkday.api.user.TokenService;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Security for a browser single-page app talking to this API from another origin:
 * <ul>
 * <li>Website: server-side sessions in an HttpOnly, SameSite=Lax cookie (no tokens in JavaScript-readable storage).</li>
 * <li>Phone apps: short-lived bearer tokens kept in the phone's secure storage (see {@link TokenService}).</li>
 * <li>CSRF protection with a double-submit cookie the Angular app echoes back in the X-XSRF-TOKEN header.</li>
 * <li>CORS limited to the configured origins, with credentials.</li>
 * <li>Every /api route requires a signed-in user except sign-up, sign-in and the CSRF bootstrap.</li>
 * <li>Hardened response headers, rate-limited auth endpoints and a request size cap.</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

	public static final String SESSION_COOKIE = "INKDAY_SESSION";

	/** Password reset and email confirmation work without signing in. */
	static final String[] PUBLIC_ACCOUNT_ENDPOINTS = { "/api/auth/password-reset", "/api/auth/password-reset/confirm",
			"/api/auth/verify-email" };

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, CookieCsrfTokenRepository csrfTokenRepository,
			SecurityContextRepository securityContextRepository, InkdayProperties properties, TokenService tokenService)
			throws Exception {
		http
			.cors(cors -> cors.configurationSource(corsConfigurationSource(properties)))
			.csrf(csrf -> csrf
				.csrfTokenRepository(csrfTokenRepository)
				.csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
				// Bearer tokens aren't sent automatically by browsers, so those requests can't be forged;
				// app sign-in endpoints set no cookies and return tokens only to the caller.
				.ignoringRequestMatchers(BearerTokenFilter::hasBearerToken)
				.ignoringRequestMatchers("/api/auth/token/login", "/api/auth/token/register", "/api/auth/token/refresh")
				// Emailed-link endpoints: a forged request can only email the owner a link, and the
				// others need the link's secret. The phone apps call them without a CSRF cookie.
				.ignoringRequestMatchers(PUBLIC_ACCOUNT_ENDPOINTS))
			.addFilterBefore(new RequestSizeLimitFilter(properties.security().maxRequestBytes(),
					properties.security().maxUploadBytes()), CsrfFilter.class)
			.addFilterBefore(new AuthRateLimitFilter(properties.security()), CsrfFilter.class)
			.addFilterBefore(new BearerTokenFilter(tokenService), AnonymousAuthenticationFilter.class)
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/auth/token/login", "/api/auth/token/register",
						"/api/auth/token/refresh").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
				.requestMatchers(HttpMethod.POST, PUBLIC_ACCOUNT_ENDPOINTS).permitAll()
				// Share links: the unguessable token in the URL is the permission.
				.requestMatchers(HttpMethod.GET, "/api/shared/*").permitAll()
				.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
				.requestMatchers("/error").permitAll()
				.requestMatchers("/api/**").authenticated()
				.anyRequest().denyAll())
			.securityContext(context -> context.securityContextRepository(securityContextRepository))
			.sessionManagement(session -> session
				.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
				.sessionFixation(fixation -> fixation.changeSessionId()))
			// Answer 401 instead of a browser Basic-auth prompt or a redirect to a login page.
			.exceptionHandling(errors -> errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.logout(logout -> logout
				.logoutUrl("/api/auth/logout")
				.logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
				.invalidateHttpSession(true)
				.clearAuthentication(true)
				.deleteCookies(SESSION_COOKIE))
			.headers(headers -> headers
				.contentSecurityPolicy(csp -> csp.policyDirectives(
						"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"))
				.frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
				.referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
				.httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(Duration.ofDays(365).toSeconds()))
				.addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
						"camera=(), microphone=(), geolocation=(), payment=(), usb=()"))
				.addHeaderWriter(new StaticHeadersWriter("Cross-Origin-Resource-Policy", "same-site")));
		return http.build();
	}

	CorsConfigurationSource corsConfigurationSource(InkdayProperties properties) {
		List<String> origins = properties.cors().allowedOrigins();
		if (origins.stream().anyMatch(origin -> origin.contains("*"))) {
			throw new IllegalStateException("inkday.cors.allowed-origins must list exact origins; wildcards are not allowed with credentials");
		}
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOrigins(origins);
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("Content-Type", "Accept", "X-XSRF-TOKEN", "Authorization"));
		config.setExposedHeaders(List.of("Content-Disposition"));
		config.setAllowCredentials(true);
		config.setMaxAge(Duration.ofHours(1));
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", config);
		return source;
	}

	/** CSRF token kept in a cookie Angular can read (but not other sites), echoed back as a header. */
	@Bean
	CookieCsrfTokenRepository csrfTokenRepository(InkdayProperties properties) {
		CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
		String domain = properties.security().cookieDomain();
		repository.setCookieCustomizer(cookie -> {
			cookie.secure(properties.security().secureCookies()).sameSite("Lax").path("/");
			// In production the website (app.<domain>) has to read the token the API (api.<domain>) sets.
			if (!domain.isBlank()) {
				cookie.domain(domain);
			}
		});
		return repository;
	}

	/**
	 * The session cookie when sign-ins are kept in the database (Spring Session, prod profile). Set
	 * here rather than through properties so it's always HttpOnly, SameSite=Lax and (over HTTPS)
	 * Secure, and keeps the name the app and logout use. Host-only: only the API reads it.
	 */
	@Bean
	CookieSerializer sessionCookieSerializer(InkdayProperties properties) {
		DefaultCookieSerializer serializer = new DefaultCookieSerializer();
		serializer.setCookieName(SESSION_COOKIE);
		serializer.setCookiePath("/");
		serializer.setUseHttpOnlyCookie(true);
		serializer.setUseSecureCookie(properties.security().secureCookies());
		serializer.setSameSite("Lax");
		return serializer;
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	/** Applied on sign-in and sign-up: new session id (no fixation) and a fresh CSRF token. */
	@Bean
	SessionAuthenticationStrategy sessionAuthenticationStrategy(CookieCsrfTokenRepository csrfTokenRepository) {
		CsrfAuthenticationStrategy csrf = new CsrfAuthenticationStrategy(csrfTokenRepository);
		csrf.setRequestHandler(new SpaCsrfTokenRequestHandler());
		return new CompositeSessionAuthenticationStrategy(List.of(new ChangeSessionIdAuthenticationStrategy(), csrf));
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	@Bean
	AuthenticationManager authenticationManager(AppUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
		provider.setPasswordEncoder(passwordEncoder);
		return new ProviderManager(provider);
	}

}
