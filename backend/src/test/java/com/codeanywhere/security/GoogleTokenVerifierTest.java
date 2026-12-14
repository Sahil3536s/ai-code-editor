package com.codeanywhere.security;

import com.codeanywhere.config.GoogleAuthProperties;
import com.codeanywhere.exception.GoogleAuthUnavailableException;
import com.codeanywhere.exception.UnauthorizedException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GoogleTokenVerifierTest {

    private static final String CLIENT_ID = "123456789-test.apps.googleusercontent.com";
    private static final String JWKS_URL = "https://www.googleapis.com/oauth2/v3/certs";
    private static KeyPair rsaKeyPair;
    private static String jwksJson;

    @BeforeAll
    static void generateKeys() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        rsaKeyPair = gen.generateKeyPair();
        RSAPublicKey pub = (RSAPublicKey) rsaKeyPair.getPublic();
        String n = Base64.getUrlEncoder().withoutPadding().encodeToString(pub.getModulus().toByteArray());
        String e = Base64.getUrlEncoder().withoutPadding().encodeToString(pub.getPublicExponent().toByteArray());
        jwksJson = """
                {"keys":[{"kid":"google-key-1","kty":"RSA","alg":"RS256","use":"sig","n":"%s","e":"%s"}]}
                """.formatted(n, e);
    }

    private GoogleTokenVerifier buildVerifier(MockRestServiceServer[] serverOut, boolean configured) {
        GoogleAuthProperties props = new GoogleAuthProperties();
        props.setClientId(configured ? CLIENT_ID : "");
        props.setJwksUrl(JWKS_URL);
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        serverOut[0] = server;
        return new GoogleTokenVerifier(props, builder.build());
    }

    private String signToken(String kid, String issuer, String audience, String sub, String email, boolean verified, Instant exp) {
        return Jwts.builder()
                .header().keyId(kid).and()
                .issuer(issuer)
                .subject(sub)
                .audience().add(audience).and()
                .claim("email", email)
                .claim("email_verified", verified)
                .claim("name", "Sahil Dev")
                .issuedAt(Date.from(Instant.now().minusSeconds(30)))
                .expiration(Date.from(exp))
                .signWith(rsaKeyPair.getPrivate(), Jwts.SIG.RS256)
                .compact();
    }

    @Test
    void verifiesValidGoogleIdTokenAndCachesJwks() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        GoogleTokenVerifier verifier = buildVerifier(holder, true);
        holder[0].expect(manyTimes(), requestTo(JWKS_URL))
                .andRespond(withSuccess(jwksJson, MediaType.APPLICATION_JSON));

        String token = signToken(
                "google-key-1",
                "https://accounts.google.com",
                CLIENT_ID,
                "sub-1001",
                "Dev.User@Example.com",
                true,
                Instant.now().plusSeconds(300)
        );

        GoogleTokenVerifier.GoogleUserClaims claims = verifier.verify(token);
        assertThat(claims.sub()).isEqualTo("sub-1001");
        assertThat(claims.email()).isEqualTo("dev.user@example.com");
        assertThat(claims.emailVerified()).isTrue();
        assertThat(claims.name()).isEqualTo("Sahil Dev");
        holder[0].verify();
    }

    @Test
    void rejectsWrongAudienceIssuerExpiredAndUnverifiedEmail() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        GoogleTokenVerifier verifier = buildVerifier(holder, true);
        holder[0].expect(manyTimes(), requestTo(JWKS_URL))
                .andRespond(withSuccess(jwksJson, MediaType.APPLICATION_JSON));

        String wrongAudience = signToken("google-key-1", "https://accounts.google.com", "other-client", "sub-1", "a@b.com", true, Instant.now().plusSeconds(60));
        String wrongIssuer = signToken("google-key-1", "https://evil.example.com", CLIENT_ID, "sub-1", "a@b.com", true, Instant.now().plusSeconds(60));
        String expired = signToken("google-key-1", "accounts.google.com", CLIENT_ID, "sub-1", "a@b.com", true, Instant.now().minusSeconds(60));
        String unverified = signToken("google-key-1", "accounts.google.com", CLIENT_ID, "sub-1", "a@b.com", false, Instant.now().plusSeconds(60));
        String unknownKid = signToken("unknown-kid", "accounts.google.com", CLIENT_ID, "sub-1", "a@b.com", true, Instant.now().plusSeconds(60));

        assertThatThrownBy(() -> verifier.verify(wrongAudience)).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> verifier.verify(wrongIssuer)).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> verifier.verify(expired)).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> verifier.verify(unverified)).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> verifier.verify(unknownKid)).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void throwsServiceUnavailableWhenUnconfiguredOrJwksFetchFails() {
        MockRestServiceServer[] holder = new MockRestServiceServer[1];
        GoogleTokenVerifier unconfigured = buildVerifier(holder, false);
        assertThatThrownBy(() -> unconfigured.verify("any-token"))
                .isInstanceOf(GoogleAuthUnavailableException.class);

        GoogleTokenVerifier failingJwks = buildVerifier(holder, true);
        holder[0].expect(requestTo(JWKS_URL)).andRespond(withServerError());
        String validToken = signToken("google-key-1", "https://accounts.google.com", CLIENT_ID, "sub-1", "a@b.com", true, Instant.now().plusSeconds(60));
        assertThatThrownBy(() -> failingJwks.verify(validToken))
                .isInstanceOf(GoogleAuthUnavailableException.class);
    }
}
