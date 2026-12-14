package com.codeanywhere.config;

import com.codeanywhere.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfigurationSource;

import java.time.Instant;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            CorsConfigurationSource corsConfigurationSource,
            SecurityProperties securityProperties,
            ExecutionProperties executionProperties,
            ObjectProvider<JwtAuthenticationFilter> jwtFilterProvider
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> {
                    headers
                            .contentTypeOptions(Customizer.withDefaults())
                            .frameOptions(frame -> frame.deny())
                            .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER));
                    if (!securityProperties.isSwaggerEnabled()) {
                        headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'none'; style-src 'unsafe-inline'; " +
                                "img-src 'none'; connect-src 'none'; font-src 'none'; " +
                                "object-src 'none'; frame-src 'none'; base-uri 'self'; form-action 'none'"
                        ));
                    }
                })
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write(String.format(
                                    "{\"success\":false,\"status\":401,\"errorType\":\"UNAUTHORIZED\"," +
                                            "\"error\":\"Authentication required.\",\"path\":\"%s\",\"timestamp\":\"%s\"}",
                                    req.getRequestURI().replace("\"", "\\\""), Instant.now()
                            ));
                        })
                        .accessDeniedHandler((req, res, deniedEx) -> {
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write(String.format(
                                    "{\"success\":false,\"status\":403,\"errorType\":\"FORBIDDEN\"," +
                                            "\"error\":\"Access denied.\",\"path\":\"%s\",\"timestamp\":\"%s\"}",
                                    req.getRequestURI().replace("\"", "\\\""), Instant.now()
                            ));
                        })
                )
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/", "/api/health", "/api/languages", "/api/auth/providers").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/info").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/google").permitAll();

                    if (executionProperties.isWorkerEnabled()) {
                        auth.requestMatchers("/internal/**").permitAll();
                    }

                    if (securityProperties.isSwaggerEnabled()) {
                        auth.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll();
                    }

                    if (securityProperties.isRequireAuthForExecute()) {
                        auth.requestMatchers(HttpMethod.POST, "/api/execute").authenticated();
                    } else {
                        auth.requestMatchers(HttpMethod.POST, "/api/execute").permitAll();
                    }

                    if (securityProperties.isRequireAuthForAi()) {
                        auth.requestMatchers(HttpMethod.POST, "/api/ai/**").authenticated();
                    } else {
                        auth.requestMatchers(HttpMethod.POST, "/api/ai/**").permitAll();
                    }

                    auth.requestMatchers("/api/auth/me", "/api/projects/**").authenticated();
                    auth.anyRequest().denyAll();
                });

        JwtAuthenticationFilter jwtFilter = jwtFilterProvider.getIfAvailable();
        if (jwtFilter != null) {
            http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }
}
