package com.goodspace.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

class AllowedOriginsTest {
    private final MockEnvironment local = environment("local");
    private final MockEnvironment production = environment("production");

    @Test
    void defaultsToTheLocalFrontendInTheLocalProfile() {
        assertThat(new AllowedOrigins("", local).values()).containsExactly("http://localhost:5173");
    }

    @Test
    void configuredOriginsReplaceTheLocalDefault() {
        assertThat(new AllowedOrigins(" https://app.example.com/, https://www.example.com:8443 ,", production).values())
                .containsExactly("https://app.example.com", "https://www.example.com:8443");
    }

    @Test
    void refusesToStartWithoutOriginsOutsideTheLocalProfile() {
        assertThatThrownBy(() -> new AllowedOrigins(" , ", production))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CENTRIX_ALLOWED_ORIGINS");
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "https://*.example.com", "app.example.com", "https://app.example.com/path", "ftp://example.com",
            "https://user@example.com", "null"})
    void rejectsAnythingThatIsNotAnExactWebOrigin(String origin) {
        assertThatThrownBy(() -> new AllowedOrigins(origin, production))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CENTRIX_ALLOWED_ORIGINS");
    }

    private static MockEnvironment environment(String profile) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        return environment;
    }
}
