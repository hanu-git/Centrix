package com.goodspace.api.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/password-reset")
public class PasswordResetController {
    private final PasswordResetService passwordResets;
    private final SessionCookie sessionCookie;

    public PasswordResetController(PasswordResetService passwordResets, SessionCookie sessionCookie) {
        this.passwordResets = passwordResets;
        this.sessionCookie = sessionCookie;
    }

    @PostMapping("/code")
    public ResponseEntity<Void> requestCode(@Valid @RequestBody CodeRequest request) {
        passwordResets.requestCode(request.email());
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetRequest request) {
        passwordResets.resetPassword(request.email(), request.code(), request.password());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessionCookie.clear().toString())
                .build();
    }

    public record CodeRequest(@NotBlank @Email @Size(max = 254) String email) {
    }

    public record ResetRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotNull @Pattern(regexp = "[0-9]{6}") String code,
            @NotBlank @Size(min = 8, max = 72) String password) {
        @AssertTrue(message = "Password must not exceed 72 UTF-8 bytes.")
        public boolean isPasswordBytesValid() {
            return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
        }
    }
}
