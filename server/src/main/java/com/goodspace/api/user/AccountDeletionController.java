package com.goodspace.api.user;

import com.goodspace.api.auth.SessionCookie;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AccountDeletionController {
    private final AccountDeletionService accounts;
    private final SessionCookie sessionCookie;

    public AccountDeletionController(AccountDeletionService accounts, SessionCookie sessionCookie) {
        this.accounts = accounts;
        this.sessionCookie = sessionCookie;
    }

    @PostMapping("/api/users/me/delete")
    public ResponseEntity<Void> delete(Principal principal, @Valid @RequestBody DeletionRequest request) {
        accounts.delete(principal.getName(), request.password());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessionCookie.clear().toString())
                .build();
    }

    public record DeletionRequest(@NotBlank @Size(max = 72) String password) {
    }
}
