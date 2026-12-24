package com.goodspace.api.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class SessionCookieTest {
    @Test
    void localCookieWorksOverPlainHttp() {
        MockEnvironment environment = new MockEnvironment();
        environment.setDefaultProfiles("local");

        var cookie = new SessionCookie(environment, 60_000).create("token");

        assertThat(cookie.getName()).isEqualTo("centrix-session");
        assertThat(cookie.isSecure()).isFalse();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    void cookieIsHttpsOnlyOutsideTheLocalProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("production");

        var cookie = new SessionCookie(environment, 60_000).create("token");

        assertThat(cookie.getName()).isEqualTo("__Host-centrix-session");
        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/");
        assertThat(cookie.getDomain()).isNull();
    }
}
