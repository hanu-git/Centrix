package com.goodspace.api.push;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Sends through Firebase Cloud Messaging's HTTP v1 API, signing in with the project's service account key. */
@Component
class FirebaseClient {
    private static final Logger log = LoggerFactory.getLogger(FirebaseClient.class);
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    /** Matches the channel in client/src/push.js. */
    private static final String CHANNEL = "ticket-updates";

    private final RestClient http;
    private final String firebaseUrl;
    private final ServiceAccount account;
    private String accessToken;
    private Instant accessTokenExpiry = Instant.EPOCH;

    FirebaseClient(
            @Value("${centrix.push.firebase-credentials}") String credentials,
            @Value("${centrix.push.firebase-url}") String firebaseUrl,
            ObjectMapper json) {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(TIMEOUT);
        requests.setReadTimeout(TIMEOUT);
        this.http = RestClient.builder().requestFactory(requests).build();
        this.firebaseUrl = firebaseUrl;
        this.account = readAccount(credentials, json);
    }

    boolean configured() {
        return account != null;
    }

    /** Returns false if the app is no longer installed on that phone. */
    boolean send(String deviceToken, PushMessage message) {
        String ticketId = String.valueOf(message.ticketId());
        Map<String, Object> body = Map.of("message", Map.of(
                "token", deviceToken,
                "notification", Map.of("title", message.title(), "body", message.body()),
                "data", Map.of("ticketId", ticketId),
                "android", Map.of(
                        "priority", "HIGH",
                        "ttl", "86400s",
                        // A newer notification about the same ticket replaces the older one.
                        "notification", Map.of("channel_id", CHANNEL, "tag", "ticket-" + ticketId))));
        try {
            http.post().uri(firebaseUrl + "/v1/projects/{project}/messages:send", account.projectId())
                    .headers(headers -> headers.setBearerAuth(accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (HttpClientErrorException exception) {
            if (exception.getStatusCode() == HttpStatus.NOT_FOUND
                    && exception.getResponseBodyAsString().contains("UNREGISTERED")) {
                return false;
            }
            throw exception;
        }
    }

    private synchronized String accessToken() {
        Instant now = Instant.now();
        if (now.isBefore(accessTokenExpiry)) {
            return accessToken;
        }
        String assertion = Jwts.builder()
                .issuer(account.email())
                .audience().single(account.tokenUri())
                .claim("scope", SCOPE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofHours(1))))
                .signWith(account.key(), Jwts.SIG.RS256)
                .compact();
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
        form.add("assertion", assertion);
        JsonNode reply = http.post().uri(account.tokenUri())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        accessToken = reply.path("access_token").asText();
        accessTokenExpiry = now.plusSeconds(reply.path("expires_in").asLong()).minus(Duration.ofMinutes(5));
        return accessToken;
    }

    /** A bad key turns push notifications off instead of stopping the API. The log never shows the key. */
    private static ServiceAccount readAccount(String credentials, ObjectMapper json) {
        if (credentials.isBlank()) {
            log.info("Push notifications are off. Not set: CENTRIX_FIREBASE_CREDENTIALS.");
            return null;
        }
        try {
            JsonNode file = json.readTree(credentials);
            byte[] key = Base64.getMimeDecoder().decode(
                    file.required("private_key").asText().replaceAll("-----[A-Z ]+-----", ""));
            ServiceAccount account = new ServiceAccount(
                    file.required("project_id").asText(),
                    file.required("client_email").asText(),
                    file.required("token_uri").asText(),
                    KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(key)));
            log.info("Push notifications are on, using Firebase project {}.", account.projectId());
            return account;
        } catch (IOException | GeneralSecurityException | IllegalArgumentException exception) {
            log.error("Push notifications are off. CENTRIX_FIREBASE_CREDENTIALS is not a Firebase service account key "
                    + "file ({}).", exception.getClass().getSimpleName());
            return null;
        }
    }

    private record ServiceAccount(String projectId, String email, String tokenUri, PrivateKey key) {
    }
}
