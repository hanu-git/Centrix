package com.goodspace.api.user;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.Instant;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserRepository users;

    public UserController(UserRepository users) {
        this.users = users;
    }

    @GetMapping("/me")
    public UserProfile currentUser(Principal principal) {
        User user = users.findByEmail(principal.getName())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Account not found."));
        return toProfile(user);
    }

    @PutMapping("/me/property-details")
    @Transactional
    public UserProfile setPropertyDetails(Principal principal, @Valid @RequestBody PropertyDetailsRequest request) {
        User user = users.findByEmail(principal.getName())
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "Account not found."));
        user.setAccountType(request.accountType());
        user.setPropertyName(request.propertyName().trim());
        user.setPropertyAddress(request.propertyAddress().trim());
        return toProfile(users.save(user));
    }

    private UserProfile toProfile(User user) {
        return new UserProfile(
                user.getName(),
                user.getEmail(),
                user.getAccountType(),
                user.getPropertyName(),
                user.getPropertyAddress(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getLastLoginAt(),
                user.getRole(),
                user.getAccountStatus(),
                user.getPhoneNumber());
    }

    public record PropertyDetailsRequest(
            @NotNull AccountType accountType,
            @NotBlank @Size(max = 120) String propertyName,
            @NotBlank @Size(max = 500) String propertyAddress) {
    }

    public record UserProfile(
            String name,
            String email,
            AccountType accountType,
            String propertyName,
            String propertyAddress,
            Instant createdAt,
            Instant updatedAt,
            Instant lastLoginAt,
            UserRole role,
            AccountStatus accountStatus,
            String phoneNumber) {
    }
}
