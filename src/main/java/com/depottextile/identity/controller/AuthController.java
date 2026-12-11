package com.depottextile.identity.controller;

import com.depottextile.identity.dto.LoginRequest;
import com.depottextile.identity.dto.PinLoginRequest;
import com.depottextile.identity.dto.SetupRequest;
import com.depottextile.identity.dto.TokenResponse;
import com.depottextile.identity.dto.UserResponse;
import com.depottextile.identity.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "First administrator, login and identity of the caller")
public class AuthController {

    private final AuthService service;

    @PostMapping("/setup")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create the first administrator; refused once the installation has a user")
    public UserResponse setUp(@Valid @RequestBody SetupRequest request) {
        return service.setUp(request);
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Log in with a password and receive an access token")
    public TokenResponse logIn(@Valid @RequestBody LoginRequest request) {
        return service.logIn(request);
    }

    @PostMapping("/pin-login")
    @SecurityRequirements
    @Operation(summary = "Log in at the register with a PIN and receive an access token")
    public TokenResponse logInWithPin(@Valid @RequestBody PinLoginRequest request) {
        return service.logInWithPin(request);
    }

    @GetMapping("/me")
    @Operation(summary = "Read the user the token belongs to")
    public UserResponse me() {
        return service.me();
    }
}
