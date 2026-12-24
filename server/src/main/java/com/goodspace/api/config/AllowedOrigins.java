package com.goodspace.api.config;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/** The frontend origins that browsers may call this API from. */
@Component
public class AllowedOrigins {
    static final String LOCAL_DEFAULT = "http://localhost:5173";

    private final List<String> values;

    public AllowedOrigins(@Value("${app.cors.allowed-origins:}") String configured, Environment environment) {
        List<String> origins = Arrays.stream(configured.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .map(AllowedOrigins::normalize)
                .toList();
        if (origins.isEmpty()) {
            if (!environment.acceptsProfiles(Profiles.of("local"))) {
                throw new IllegalStateException(
                        "CENTRIX_ALLOWED_ORIGINS must be configured outside the local profile.");
            }
            origins = List.of(LOCAL_DEFAULT);
        }
        this.values = origins;
    }

    public List<String> values() {
        return values;
    }

    private static String normalize(String origin) {
        String candidate = origin.endsWith("/") ? origin.substring(0, origin.length() - 1) : origin;
        URI uri;
        try {
            uri = URI.create(candidate);
        } catch (IllegalArgumentException exception) {
            throw invalid(origin);
        }
        boolean webScheme = "https".equals(uri.getScheme()) || "http".equals(uri.getScheme());
        if (!webScheme || uri.getHost() == null || !candidate.equals(uri.getScheme() + "://" + uri.getAuthority())
                || uri.getUserInfo() != null) {
            throw invalid(origin);
        }
        return candidate.toLowerCase(java.util.Locale.ROOT);
    }

    private static IllegalArgumentException invalid(String origin) {
        return new IllegalArgumentException("CENTRIX_ALLOWED_ORIGINS contains \"" + origin
                + "\". Use full origins such as https://app.example.com, separated by commas; wildcards are not supported.");
    }
}
