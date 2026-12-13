package com.codeanywhere.security;

import com.codeanywhere.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    @Test
    void rejectsMissingOrShortJwtSecret() {
        JwtProperties emptyProps = new JwtProperties();
        emptyProps.setSecret("");
        JwtService emptyService = new JwtService(emptyProps);
        assertThatThrownBy(emptyService::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        JwtProperties shortProps = new JwtProperties();
        shortProps.setSecret("too-short");
        JwtService shortService = new JwtService(shortProps);
        assertThatThrownBy(shortService::init)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void generatesAndValidatesJwtAndRejectsTamperedOrExpiredTokens() {
        JwtProperties props = new JwtProperties();
        props.setSecret("0123456789abcdef0123456789abcdef-unit-test");
        props.setExpirationSeconds(3600L);
        props.setIssuer("codeanywhere");

        JwtService jwtService = new JwtService(props);
        jwtService.init();

        UUID userId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, "alice", "alice@example.com", "hash");
        String token = jwtService.generateToken(principal);

        Claims claims = jwtService.parseAndValidate(token);
        assertThat(jwtService.extractUserId(claims)).isEqualTo(userId);
        assertThat(claims.get("username", String.class)).isEqualTo("alice");

        String tampered = token.substring(0, token.length() - 4) + "xxxx";
        assertThatThrownBy(() -> jwtService.parseAndValidate(tampered))
                .isInstanceOf(JwtException.class);

        JwtProperties expiredProps = new JwtProperties();
        expiredProps.setSecret(props.getSecret());
        expiredProps.setExpirationSeconds(-10L);
        expiredProps.setIssuer("codeanywhere");
        JwtService expiredService = new JwtService(expiredProps);
        expiredService.init();
        String expiredToken = expiredService.generateToken(principal);
        assertThatThrownBy(() -> jwtService.parseAndValidate(expiredToken))
                .isInstanceOf(JwtException.class);
    }
}
