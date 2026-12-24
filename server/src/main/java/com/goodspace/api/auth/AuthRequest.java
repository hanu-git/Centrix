package com.goodspace.api.auth;

import com.goodspace.api.user.AccountType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

public record AuthRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @Size(min = 1, max = 80) String name,
        AccountType accountType,
        @Size(max = 120) String propertyName,
        @Size(max = 500) String propertyAddress
) {
    @AssertTrue(message = "Password must not exceed 72 UTF-8 bytes.")
    public boolean isPasswordBytesValid() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
