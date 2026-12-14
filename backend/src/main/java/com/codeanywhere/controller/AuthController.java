package com.codeanywhere.controller;

import com.codeanywhere.dto.AuthProvidersResponse;
import com.codeanywhere.dto.AuthResponse;
import com.codeanywhere.dto.GoogleLoginRequest;
import com.codeanywhere.dto.LoginRequest;
import com.codeanywhere.dto.RegisterRequest;
import com.codeanywhere.dto.UserDto;
import com.codeanywhere.entity.User;
import com.codeanywhere.exception.ResourceNotFoundException;
import com.codeanywhere.repository.UserRepository;
import com.codeanywhere.security.UserPrincipal;
import com.codeanywhere.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Profile("!worker")
@Tag(name = "Authentication", description = "User registration, login, and current user profile")
public class AuthController {

    private final AuthService authService;
    private final UserRepository userRepository;

    public AuthController(AuthService authService, UserRepository userRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
    }

    @GetMapping("/providers")
    @Operation(summary = "List configured authentication providers for login")
    public ResponseEntity<AuthProvidersResponse> providers() {
        return ResponseEntity.ok(authService.getProviders());
    }

    @PostMapping("/register")
    @Operation(summary = "Register a new user account")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email or username and obtain a JWT token")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/google")
    @Operation(summary = "Authenticate using a verified Google ID token and obtain a JWT token")
    public ResponseEntity<AuthResponse> googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
        return ResponseEntity.ok(authService.loginWithGoogle(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user profile", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<UserDto> me(@AuthenticationPrincipal UserPrincipal principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        return ResponseEntity.ok(UserDto.from(user));
    }
}
