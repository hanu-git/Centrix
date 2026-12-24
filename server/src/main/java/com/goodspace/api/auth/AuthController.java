package com.goodspace.api.auth;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final SessionCookie sessionCookie;

    public AuthController(AuthService authService, SessionCookie sessionCookie) {
        this.authService = authService;
        this.sessionCookie = sessionCookie;
    }

    /**
     * Returns the CSRF token in the body because a frontend on another subdomain cannot read the API's cookies.
     * CORS stops other sites from reading this response.
     */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken());
    }

    @PostMapping("/signup")
    public ResponseEntity<AuthResponse> signup(@Valid @RequestBody AuthRequest request) {
        return signedIn(HttpStatus.CREATED, authService.signup(request));
    }

    @PostMapping("/employee-signup")
    public ResponseEntity<AuthResponse> employeeSignup(@Valid @RequestBody EmployeeSignupRequest request) {
        return signedIn(HttpStatus.CREATED, authService.employeeSignup(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request) {
        return signedIn(HttpStatus.OK, authService.login(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessionCookie.clear().toString())
                .build();
    }

    private ResponseEntity<AuthResponse> signedIn(HttpStatus status, AuthResponse account) {
        ResponseCookie cookie = sessionCookie.create(account.token());
        return ResponseEntity.status(status).header(HttpHeaders.SET_COOKIE, cookie.toString()).body(account);
    }
}
