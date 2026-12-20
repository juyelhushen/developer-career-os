package com.developercareeros.api.security.config;

import com.developercareeros.api.identity.config.IdentityProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import java.util.Set;

@Configuration
public class SecurityConfig {

    private static final Set<String> PUBLIC_AUTH_POSTS = Set.of(
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/verify-email",
            "/api/v1/auth/resend-verification",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout"
    );
    private static final Set<String> COOKIE_CSRF_POSTS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout"
    );

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            IdentityProperties identityProperties,
            Environment environment
    ) throws Exception {
        if (environment.acceptsProfiles(Profiles.of("dev & !prod"))) {
            http.cors(Customizer.withDefaults());
        }
        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfTokenRepository(identityProperties))
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        .requireCsrfProtectionMatcher(SecurityConfig::requiresCookieCsrf)
                )
//                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                            .requestMatchers(HttpMethod.GET, "/api/v1/auth/csrf").permitAll()
                            .requestMatchers(HttpMethod.POST, PUBLIC_AUTH_POSTS.toArray(String[]::new)).permitAll()
                    .requestMatchers(
                            HttpMethod.POST,
                            "/api/v1/auth/login"
                    ).permitAll();
                    if (environment.acceptsProfiles(Profiles.of("dev"))) {
                        auth.requestMatchers(
                                "/v3/api-docs/**",
                                "/v3/api-docs.yaml",
                                "/swagger-ui/**",
                                "/swagger-ui.html"
                        ).permitAll();
                    }
                    auth.anyRequest().authenticated();
                })
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(Customizer.withDefaults()));
        return http.build();
    }

    private static CsrfTokenRepository csrfTokenRepository(IdentityProperties properties) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookieCustomizer(cookie -> cookie
                .secure(properties.refreshCookie().secure())
                .sameSite("Lax")
                .path("/"));
        return repository;
    }

    private static boolean requiresCookieCsrf(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isBlank() || "/".equals(path)) {
            path = request.getRequestURI();
            String contextPath = request.getContextPath();
            if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
                path = path.substring(contextPath.length());
            }
        }
        return HttpMethod.POST.matches(request.getMethod())
                && COOKIE_CSRF_POSTS.contains(path);
    }
}
