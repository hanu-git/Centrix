package com.goodspace.api.auth;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * The cookie that carries the login token. Browser scripts cannot read it. Outside the local profile it is
 * HTTPS-only and uses the {@code __Host-} prefix, so another subdomain cannot set or replace it.
 */
@Component
public class SessionCookie {
    static final String SAME_SITE = "Strict";

    private final boolean secure;
    private final Duration maxAge;

    public SessionCookie(Environment environment, @Value("${app.jwt.expiration-ms}") long expirationMs) {
        this.secure = !environment.acceptsProfiles(Profiles.of("local"));
        this.maxAge = Duration.ofMillis(expirationMs);
    }

    public ResponseCookie create(String token) {
        return build(token, maxAge);
    }

    public ResponseCookie clear() {
        return build("", Duration.ZERO);
    }

    public Optional<String> read(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, name("centrix-session"));
        return Optional.ofNullable(cookie).map(Cookie::getValue).filter(value -> !value.isBlank());
    }

    /** Applies the same HTTPS-only naming and attributes to the CSRF cookie. */
    public String csrfCookieName() {
        return name("centrix-csrf");
    }

    public ResponseCookie.ResponseCookieBuilder harden(ResponseCookie.ResponseCookieBuilder cookie) {
        return cookie.httpOnly(true).secure(secure).sameSite(SAME_SITE).path("/");
    }

    private ResponseCookie build(String value, Duration age) {
        return harden(ResponseCookie.from(name("centrix-session"), value)).maxAge(age).build();
    }

    private String name(String baseName) {
        return secure ? "__Host-" + baseName : baseName;
    }
}
