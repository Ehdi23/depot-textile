package com.depottextile.identity.controller;

import com.depottextile.identity.dto.PasswordRequest;
import com.depottextile.identity.dto.PinRequest;
import com.depottextile.identity.dto.UserCreateRequest;
import com.depottextile.identity.dto.UserResponse;
import com.depottextile.identity.dto.UserUpdateRequest;
import com.depottextile.identity.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "User", description = "Accounts of the installation: administrators only")
public class UserController {

    private final UserService service;

    @GetMapping
    @Operation(summary = "List the users, by page")
    public PagedModel<UserResponse> list(@ParameterObject @PageableDefault(sort = "username") Pageable pageable) {
        return new PagedModel<>(service.list(pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a user, with a password and optionally a PIN for the register")
    public UserResponse create(@Valid @RequestBody UserCreateRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change the name, role or activity of a user; one active administrator must remain")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UserUpdateRequest request) {
        return service.update(id, request);
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Replace the password of a user")
    public void changePassword(@PathVariable UUID id, @Valid @RequestBody PasswordRequest request) {
        service.changePassword(id, request);
    }

    @PutMapping("/{id}/pin")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Replace the PIN of a user")
    public void changePin(@PathVariable UUID id, @Valid @RequestBody PinRequest request) {
        service.changePin(id, request);
    }
}
