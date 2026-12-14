package com.codeanywhere.service;

import com.codeanywhere.config.GoogleAuthProperties;
import com.codeanywhere.dto.AuthProvidersResponse;
import com.codeanywhere.dto.AuthResponse;
import com.codeanywhere.dto.GoogleLoginRequest;
import com.codeanywhere.dto.LoginRequest;
import com.codeanywhere.dto.RegisterRequest;
import com.codeanywhere.dto.UserDto;
import com.codeanywhere.entity.User;
import com.codeanywhere.exception.ConflictException;
import com.codeanywhere.exception.GoogleAuthUnavailableException;
import com.codeanywhere.exception.UnauthorizedException;
import com.codeanywhere.repository.UserRepository;
import com.codeanywhere.security.GoogleTokenVerifier;
import com.codeanywhere.security.JwtService;
import com.codeanywhere.security.UserPrincipal;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
@Profile("!worker")
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final GoogleAuthProperties googleAuthProperties;
    private final GoogleTokenVerifier googleTokenVerifier;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            GoogleAuthProperties googleAuthProperties,
            GoogleTokenVerifier googleTokenVerifier
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.googleAuthProperties = googleAuthProperties;
        this.googleTokenVerifier = googleTokenVerifier;
    }

    public AuthProvidersResponse getProviders() {
        boolean configured = googleAuthProperties.isConfigured();
        String clientId = configured ? googleAuthProperties.getClientId().trim() : null;
        return new AuthProvidersResponse(new AuthProvidersResponse.GoogleProvider(configured, clientId));
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("An account with this email already exists.");
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ConflictException("This username is already taken.");
        }

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setAuthProvider("LOCAL");
        User saved = userRepository.save(user);

        return issueAuthResponse(saved);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String identifier = request.identifier().trim();
        User user = userRepository.findByEmailIgnoreCase(identifier)
                .or(() -> userRepository.findByUsernameIgnoreCase(identifier))
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials."));

        if (user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid credentials.");
        }

        return issueAuthResponse(user);
    }

    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
        if (!googleAuthProperties.isConfigured()) {
            throw new GoogleAuthUnavailableException("Google Sign-In is not configured on this server.");
        }

        GoogleTokenVerifier.GoogleUserClaims claims = googleTokenVerifier.verify(request.idToken());
        String email = claims.email().trim().toLowerCase(Locale.ROOT);
        if (email.length() > 120) {
            throw new UnauthorizedException("Google account email exceeds maximum length.");
        }

        User user = userRepository.findByGoogleSub(claims.sub()).orElse(null);
        if (user == null) {
            User existingByEmail = userRepository.findByEmailIgnoreCase(email).orElse(null);
            if (existingByEmail != null) {
                if (existingByEmail.getGoogleSub() != null && !existingByEmail.getGoogleSub().equals(claims.sub())) {
                    throw new ConflictException("This email is already linked to another Google account.");
                }
                existingByEmail.setGoogleSub(claims.sub());
                if ("LOCAL".equalsIgnoreCase(existingByEmail.getAuthProvider())) {
                    existingByEmail.setAuthProvider("LOCAL,GOOGLE");
                } else if (existingByEmail.getAuthProvider() == null || existingByEmail.getAuthProvider().isBlank()) {
                    existingByEmail.setAuthProvider("GOOGLE");
                }
                user = userRepository.save(existingByEmail);
            } else {
                User created = new User();
                created.setUsername(generateUniqueUsername(claims.name(), email));
                created.setEmail(email);
                created.setPasswordHash(null);
                created.setAuthProvider("GOOGLE");
                created.setGoogleSub(claims.sub());
                user = userRepository.save(created);
            }
        }

        return issueAuthResponse(user);
    }

    private AuthResponse issueAuthResponse(User user) {
        UserPrincipal principal = UserPrincipal.from(user);
        String token = jwtService.generateToken(principal);
        return AuthResponse.bearer(token, jwtService.getExpirationSeconds(), UserDto.from(user));
    }

    private String generateUniqueUsername(String displayName, String email) {
        String source = (displayName != null && !displayName.isBlank())
                ? displayName
                : email.substring(0, Math.max(1, email.indexOf('@')));

        String sanitized = source.trim()
                .replaceAll("[^a-zA-Z0-9_-]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^[_-]+|[_-]+$", "");

        if (sanitized.length() < 3) {
            sanitized = ("user_" + sanitized).replaceAll("_+$", "");
            if (sanitized.length() < 3) {
                sanitized = "user";
            }
        }
        if (sanitized.length() > 40) {
            sanitized = sanitized.substring(0, 40);
        }

        if (!userRepository.existsByUsernameIgnoreCase(sanitized)) {
            return sanitized;
        }

        for (int attempt = 1; attempt <= 20; attempt++) {
            String candidate = sanitized + "_" + attempt;
            if (candidate.length() > 50) {
                candidate = sanitized.substring(0, Math.min(sanitized.length(), 50 - String.valueOf(attempt).length() - 1))
                        + "_" + attempt;
            }
            if (!userRepository.existsByUsernameIgnoreCase(candidate)) {
                return candidate;
            }
        }

        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String truncated = sanitized.substring(0, Math.min(sanitized.length(), 41));
        return truncated + "_" + suffix;
    }
}
