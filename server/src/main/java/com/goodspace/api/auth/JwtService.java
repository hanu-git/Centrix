package com.goodspace.api.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private static final String SESSION_VERSION = "ver";

    private volatile SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${app.jwt.secret:}") String secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs,
            Environment environment) {
        if (secret != null && !secret.isBlank()) {
            byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
            if (keyBytes.length < 32) {
                throw new IllegalArgumentException("JWT_SECRET must be at least 32 bytes long.");
            }
            this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        } else if (!isLocalProfile(environment)) {
            throw new IllegalStateException("JWT_SECRET must be configured outside the local profile.");
        }
        this.expirationMs = expirationMs;
    }

    public String createToken(String email, int sessionVersion) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(email)
                .claim(SESSION_VERSION, sessionVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(expirationMs)))
                .signWith(signingKey())
                .compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser().verifyWith(signingKey()).build().parseSignedClaims(token).getPayload();
    }

    /** Tokens issued before session versions existed count as version 0, which every account started with. */
    static int sessionVersion(Claims claims) {
        Integer version = claims.get(SESSION_VERSION, Integer.class);
        return version == null ? 0 : version;
    }

    private SecretKey signingKey() {
        SecretKey key = signingKey;
        if (key == null) {
            synchronized (this) {
                key = signingKey;
                if (key == null) {
                    byte[] keyBytes = new byte[32];
                    new SecureRandom().nextBytes(keyBytes);
                    key = Keys.hmacShaKeyFor(keyBytes);
                    signingKey = key;
                }
            }
        }
        return key;
    }

    private static boolean isLocalProfile(Environment environment) {
        String[] activeProfiles = environment.getActiveProfiles();
        return activeProfiles.length == 0
                ? Arrays.asList(environment.getDefaultProfiles()).contains("local")
                : Arrays.asList(activeProfiles).contains("local");
    }
}
