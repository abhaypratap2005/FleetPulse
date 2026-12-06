package com.ord.ordsystem.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Spring Security configuration.
 * <ul>
 *   <li>Stateless JWT — no HTTP session.</li>
 *   <li>CSRF disabled (safe for stateless Bearer-token APIs).</li>
 *   <li>401 for unauthenticated; 403 for authenticated but unauthorized.</li>
 *   <li>Fine-grained authorization via {@code @PreAuthorize} on controllers.</li>
 *   <li>WebSocket STOMP handshakes permitted on HTTP level and authenticated via JWT on STOMP CONNECT.</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtTokenProvider tokenProvider;
    private final UserDetailsServiceImpl userDetailsService;
    private final String allowedOrigins;

    public SecurityConfig(JwtTokenProvider tokenProvider,
                          UserDetailsServiceImpl userDetailsService,
                          @Value("${fleetpulse.cors.allowed-origins:http://localhost:5173,http://localhost:3000,http://localhost}") String allowedOrigins) {
        this.tokenProvider    = tokenProvider;
        this.userDetailsService = userDetailsService;
        this.allowedOrigins   = allowedOrigins;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(tokenProvider);
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        var provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(Customizer.withDefaults())

            // ── Stateless — no sessions ────────────────────────
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            // ── CSRF: disabled for stateless JWT APIs ──────────
            .csrf(AbstractHttpConfigurer::disable)

            // ── 401 on unauthenticated (not 302 redirect) ─────
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
            )

            // ── Route-level access rules ───────────────────────
            .authorizeHttpRequests(auth -> auth
                // Public — auth endpoints
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/refresh").permitAll()

                // Public — WebSocket/SockJS HTTP handshake (JWT checked on STOMP CONNECT)
                .requestMatchers("/ws/live/**", "/ws/live-raw/**").permitAll()

                // Public — OpenAPI / Swagger
                .requestMatchers(
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/v3/api-docs/**"
                ).permitAll()

                // Public — Actuator health/readiness & Prometheus scrape
                .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()

                // Everything else requires authentication;
                // fine-grained role checks are done via @PreAuthorize on controllers
                .anyRequest().authenticated()
            )

            // ── JWT filter before UsernamePasswordAuthFilter ───
            .addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class)

            // ── Auth provider ──────────────────────────────────
            .authenticationProvider(authenticationProvider());

        return http.build();
    }
}
