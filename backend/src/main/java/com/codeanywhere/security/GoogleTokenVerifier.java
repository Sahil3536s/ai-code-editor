package com.codeanywhere.security;

import com.codeanywhere.config.GoogleAuthProperties;
import com.codeanywhere.exception.GoogleAuthUnavailableException;
import com.codeanywhere.exception.UnauthorizedException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Header;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@Profile("!worker")
public class GoogleTokenVerifier {

    private static final Set<String> VALID_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com"
    );
    private static final long JWKS_CACHE_TTL_MS = 3_600_000L;
    private static final long MIN_REFRESH_INTERVAL_MS = 10_000L;

    private final GoogleAuthProperties properties;
    private final RestClient restClient;
    private final Object cacheLock = new Object();

    private volatile Map<String, PublicKey> cachedKeys = Map.of();
    private volatile long lastFetchedAtMs = 0L;

    @Autowired
    public GoogleTokenVerifier(GoogleAuthProperties properties) {
        this(properties, buildRestClient(properties.getTimeoutMs()));
    }

    GoogleTokenVerifier(GoogleAuthProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    private static RestClient buildRestClient(int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int boundedTimeout = Math.max(1000, timeoutMs);
        factory.setConnectTimeout(boundedTimeout);
        factory.setReadTimeout(boundedTimeout);
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public GoogleUserClaims verify(String idToken) {
        if (!properties.isConfigured()) {
            throw new GoogleAuthUnavailableException("Google Sign-In is not configured on this server.");
        }
        if (idToken == null || idToken.isBlank()) {
            throw new UnauthorizedException("Google ID token is required.");
        }

        String expectedClientId = properties.getClientId().trim();

        Claims claims;
        try {
            claims = Jwts.parser()
                    .keyLocator(this::resolveSigningKey)
                    .requireAudience(expectedClientId)
                    .build()
                    .parseSignedClaims(idToken.trim())
                    .getPayload();
        } catch (GoogleAuthUnavailableException ex) {
            throw ex;
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("Invalid or expired Google sign-in token.");
        }

        String issuer = claims.getIssuer();
        if (issuer == null || !VALID_ISSUERS.contains(issuer)) {
            throw new UnauthorizedException("Invalid Google token issuer.");
        }

        String subject = claims.getSubject();
        String email = claims.get("email", String.class);
        Boolean emailVerified = claims.get("email_verified", Boolean.class);
        String name = claims.get("name", String.class);

        if (subject == null || subject.isBlank() || email == null || email.isBlank()) {
            throw new UnauthorizedException("Google token missing required identity claims.");
        }
        if (!Boolean.TRUE.equals(emailVerified)) {
            throw new UnauthorizedException("Google account email must be verified.");
        }

        return new GoogleUserClaims(subject.trim(), email.trim().toLowerCase(), true, name);
    }

    private PublicKey resolveSigningKey(Header header) {
        if (!(header instanceof JwsHeader jwsHeader)) {
            throw new UnauthorizedException("Unsupported Google token header.");
        }
        String alg = jwsHeader.getAlgorithm();
        if (!"RS256".equalsIgnoreCase(alg)) {
            throw new UnauthorizedException("Unsupported Google token signature algorithm.");
        }
        String kid = jwsHeader.getKeyId();
        if (kid == null || kid.isBlank()) {
            throw new UnauthorizedException("Google token missing key identifier.");
        }

        PublicKey key = getKeys(false).get(kid);
        if (key == null) {
            key = getKeys(true).get(kid);
        }
        if (key == null) {
            throw new UnauthorizedException("Unknown Google signing key.");
        }
        return key;
    }

    private Map<String, PublicKey> getKeys(boolean forceRefresh) {
        long now = Instant.now().toEpochMilli();
        Map<String, PublicKey> current = cachedKeys;
        if (!forceRefresh && !current.isEmpty() && (now - lastFetchedAtMs) < JWKS_CACHE_TTL_MS) {
            return current;
        }

        synchronized (cacheLock) {
            now = Instant.now().toEpochMilli();
            if (!forceRefresh && !cachedKeys.isEmpty() && (now - lastFetchedAtMs) < JWKS_CACHE_TTL_MS) {
                return cachedKeys;
            }
            if (forceRefresh && !cachedKeys.isEmpty() && (now - lastFetchedAtMs) < MIN_REFRESH_INTERVAL_MS) {
                return cachedKeys;
            }

            try {
                JwksResponse jwks = restClient.get()
                        .uri(properties.getJwksUrl())
                        .retrieve()
                        .body(JwksResponse.class);

                if (jwks == null || jwks.keys() == null || jwks.keys().isEmpty()) {
                    throw new GoogleAuthUnavailableException("Google identity certificates are currently unavailable.");
                }

                Map<String, PublicKey> parsed = new HashMap<>();
                KeyFactory rsaFactory = KeyFactory.getInstance("RSA");
                for (JwkKey jwk : jwks.keys()) {
                    if ("RSA".equalsIgnoreCase(jwk.kty()) && jwk.kid() != null && jwk.n() != null && jwk.e() != null) {
                        BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.n()));
                        BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.e()));
                        PublicKey publicKey = rsaFactory.generatePublic(new RSAPublicKeySpec(modulus, exponent));
                        parsed.put(jwk.kid(), publicKey);
                    }
                }

                if (parsed.isEmpty()) {
                    throw new GoogleAuthUnavailableException("No valid RSA signing keys returned by Google.");
                }

                this.cachedKeys = Map.copyOf(parsed);
                this.lastFetchedAtMs = now;
                return this.cachedKeys;
            } catch (GoogleAuthUnavailableException ex) {
                throw ex;
            } catch (RestClientException ex) {
                log.warn("Failed to fetch Google JWKS from {}: {}", properties.getJwksUrl(), ex.getMessage());
                throw new GoogleAuthUnavailableException("Unable to verify Google credentials right now.", ex);
            } catch (Exception ex) {
                log.warn("Failed to parse Google JWKS: {}", ex.getMessage());
                throw new GoogleAuthUnavailableException("Unable to process Google identity certificates.", ex);
            }
        }
    }

    public record GoogleUserClaims(String sub, String email, boolean emailVerified, String name) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record JwksResponse(List<JwkKey> keys) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record JwkKey(String kid, String kty, String alg, String use, String n, String e) {}
}
