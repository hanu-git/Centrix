package com.goodspace.api.auth;

import com.goodspace.api.user.User;
import com.goodspace.api.user.AccountType;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.UserRepository;
import com.goodspace.api.user.UserRole;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public AuthResponse signup(AuthRequest request) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required.");
        }
        if (request.accountType() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a residential community or corporate account.");
        }
        String propertyName = request.propertyName() == null ? "" : request.propertyName().trim();
        if (propertyName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Property name is required.");
        }
        String propertyAddress = request.propertyAddress() == null ? "" : request.propertyAddress().trim();
        if (propertyAddress.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Property address is required.");
        }
        User user = new User(
                name,
                email,
                passwordEncoder.encode(request.password()),
                request.accountType(),
                propertyName,
                propertyAddress);
        user.setLastLoginAt(Instant.now());
        try {
            return createResponse(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
    }

    public AuthResponse employeeSignup(EmployeeSignupRequest request) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
        User employee = User.employee(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                request.phoneNumber().trim());
        try {
            return createResponse(users.saveAndFlush(employee));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
    }

    @Transactional
    public AuthResponse login(AuthRequest request) {
        String email = normalizeEmail(request.email());
        User user = users.findByEmail(email)
                .filter(account -> passwordEncoder.matches(request.password(), account.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect."));
        if (user.getAccountStatus() == AccountStatus.REJECTED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not approved for access.");
        }
        user.setLastLoginAt(Instant.now());
        user = users.saveAndFlush(user);
        return createResponse(user);
    }

    private AuthResponse createResponse(User user) {
        return new AuthResponse(
                jwtService.createToken(user.getEmail(), user.getSessionVersion()),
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

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
