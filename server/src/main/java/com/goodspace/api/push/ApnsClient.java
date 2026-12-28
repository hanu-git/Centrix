package com.goodspace.api.push;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Sends to iPhones and iPads through the Apple Push Notification service, signing in with a key (.p8 file) from the
 * Apple Developer site. Apple only accepts HTTP/2, which the JDK's own client speaks.
 */
@Component
class ApnsClient {
    private static final Logger log = LoggerFactory.getLogger(ApnsClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    /** Apple rejects tokens older than an hour and too many new ones, so each is used for 50 minutes. */
    private static final Duration TOKEN_LIFETIME = Duration.ofMinutes(50);

    enum Delivery { DELIVERED, DELIVERED_TO_SANDBOX, UNREACHABLE }

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(TIMEOUT)
            .build();
    private final String url;
    private final String sandboxUrl;
    private final String topic;
    private final String keyId;
    private final String teamId;
    private final PrivateKey key;
    private final ObjectMapper json;
    private String authToken;
    private Instant authTokenExpiry = Instant.EPOCH;

    ApnsClient(
            @Value("${centrix.push.apns-key}") String key,
            @Value("${centrix.push.apns-key-id}") String keyId,
            @Value("${centrix.push.apns-team-id}") String teamId,
            @Value("${centrix.push.apns-topic}") String topic,
            @Value("${centrix.push.apns-url}") String url,
            @Value("${centrix.push.apns-sandbox-url}") String sandboxUrl,
            ObjectMapper json) {
        this.url = url;
        this.sandboxUrl = sandboxUrl;
        this.topic = topic;
        this.keyId = keyId.strip();
        this.teamId = teamId.strip();
        this.json = json;
        this.key = readKey(key, this.keyId, this.teamId);
    }

    boolean configured() {
        return key != null;
    }

    /**
     * Phones registered as APNS are tried on Apple's production server first. Apple calls a token from a development
     * build a bad device token there, so it is then tried on the sandbox, and the caller remembers that it worked.
     */
    Delivery send(String deviceToken, PushService service, PushMessage message) {
        if (service == PushService.APNS) {
            Reply reply = post(url, deviceToken, message);
            if (reply.delivered()) {
                return Delivery.DELIVERED;
            }
            if (!reply.badDeviceToken()) {
                return reply.unreachable() ? Delivery.UNREACHABLE : reply.fail();
            }
        }
        Reply reply = post(sandboxUrl, deviceToken, message);
        if (reply.delivered()) {
            return service == PushService.APNS ? Delivery.DELIVERED_TO_SANDBOX : Delivery.DELIVERED;
        }
        return reply.unreachable() || reply.badDeviceToken() ? Delivery.UNREACHABLE : reply.fail();
    }

    private Reply post(String server, String deviceToken, PushMessage message) {
        String ticketId = String.valueOf(message.ticketId());
        HttpRequest request = HttpRequest.newBuilder(URI.create(server + "/3/device/" + deviceToken))
                .timeout(TIMEOUT)
                .header("authorization", "bearer " + authToken())
                .header("apns-topic", topic)
                .header("apns-push-type", "alert")
                .header("apns-priority", "10")
                .header("apns-expiration", String.valueOf(Instant.now().plus(Duration.ofDays(1)).getEpochSecond()))
                // A newer notification about the same ticket replaces the older one.
                .header("apns-collapse-id", "ticket-" + ticketId)
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body(message, ticketId)))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            String reason = response.statusCode() == 200 ? "" : json.readTree(response.body()).path("reason").asText();
            if (response.statusCode() == 403 && "ExpiredProviderToken".equals(reason)) {
                expireAuthToken();
            }
            return new Reply(response.statusCode(), reason);
        } catch (IOException exception) {
            throw new ApnsException("Apple could not be reached: " + exception.getMessage());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ApnsException("Interrupted while sending to Apple.");
        }
    }

    private String body(PushMessage message, String ticketId) {
        try {
            return json.writeValueAsString(Map.of(
                    "aps", Map.of(
                            "alert", Map.of("title", message.title(), "body", message.body()),
                            "sound", "default"),
                    "ticketId", ticketId));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private synchronized String authToken() {
        Instant now = Instant.now();
        if (now.isAfter(authTokenExpiry)) {
            authToken = Jwts.builder()
                    .header().keyId(keyId).and()
                    .issuer(teamId)
                    .issuedAt(Date.from(now))
                    .signWith(key, Jwts.SIG.ES256)
                    .compact();
            authTokenExpiry = now.plus(TOKEN_LIFETIME);
        }
        return authToken;
    }

    private synchronized void expireAuthToken() {
        authTokenExpiry = Instant.EPOCH;
    }

    /** A bad or incomplete key turns iPhone notifications off instead of stopping the API. The log never shows it. */
    private static PrivateKey readKey(String key, String keyId, String teamId) {
        List<String> missing = new ArrayList<>();
        if (key.isBlank()) {
            missing.add("CENTRIX_APNS_KEY");
        }
        if (keyId.isBlank()) {
            missing.add("CENTRIX_APNS_KEY_ID");
        }
        if (teamId.isBlank()) {
            missing.add("CENTRIX_APNS_TEAM_ID");
        }
        if (!missing.isEmpty()) {
            log.info("iPhone and iPad notifications are off. Not set: {}.", String.join(", ", missing));
            return null;
        }
        try {
            // Some hosting dashboards keep the file's line breaks as the two characters \n.
            String base64 = key.replace("\\n", "\n").replaceAll("-----[A-Z ]+-----", "");
            PrivateKey parsed = KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getMimeDecoder().decode(base64)));
            log.info("iPhone and iPad notifications are on, using Apple key {}.", keyId);
            return parsed;
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            log.error("iPhone and iPad notifications are off. CENTRIX_APNS_KEY is not the text of an Apple .p8 key "
                    + "file ({}).", exception.getClass().getSimpleName());
            return null;
        }
    }

    private record Reply(int status, String reason) {
        boolean delivered() {
            return status == 200;
        }

        boolean badDeviceToken() {
            return status == 400 && "BadDeviceToken".equals(reason);
        }

        /** The app was removed from the phone, or notifications were turned off for good. */
        boolean unreachable() {
            return status == 410;
        }

        Delivery fail() {
            throw new ApnsException("Apple answered " + status + " " + reason + ".");
        }
    }

    static class ApnsException extends RuntimeException {
        ApnsException(String message) {
            super(message);
        }
    }
}
