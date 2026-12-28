package com.goodspace.api.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goodspace.api.push.PushDevices.PushDevice;
import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.user.User;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Runs ticket events against a real database and a fake Apple Push Notification service. Firebase is off here. */
class ApplePushNotificationsTest extends ApiIntegrationTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final KeyPair KEY = Jwts.SIG.ES256.keyPair().build();
    private static final String KEY_ID = "KEY1234567";
    private static final String TEAM_ID = "TEAM123456";
    private static final List<Sent> SENT = new CopyOnWriteArrayList<>();
    private static final HttpServer APPLE = startApple();
    private static final String APPLE_URL = "http://127.0.0.1:" + APPLE.getAddress().getPort();

    @Autowired
    private PushDevices devices;

    @DynamicPropertySource
    static void pushProperties(DynamicPropertyRegistry registry) {
        registry.add("centrix.push.apns-url", () -> APPLE_URL + "/production");
        registry.add("centrix.push.apns-sandbox-url", () -> APPLE_URL + "/sandbox");
        // The line breaks arrive as the two characters \n, as some hosting dashboards store them.
        registry.add("centrix.push.apns-key", () -> "-----BEGIN PRIVATE KEY-----\\n"
                + Base64.getEncoder().encodeToString(KEY.getPrivate().getEncoded()) + "\\n-----END PRIVATE KEY-----");
        registry.add("centrix.push.apns-key-id", () -> KEY_ID);
        registry.add("centrix.push.apns-team-id", () -> TEAM_ID);
    }

    @AfterAll
    static void stopApple() {
        APPLE.stop(0);
    }

    @Test
    void anIPhoneGetsTicketUpdatesFromApple() throws Exception {
        String phone = register(signIn(admin()));

        long ticketId = openTicket(signIn(customer()));

        await().until(() -> !sentTo(phone).isEmpty());
        Sent sent = sentTo(phone).get(0);
        assertThat(sent.server()).isEqualTo("production");
        assertThat(sent.headers()).containsEntry("apns-topic", "com.centrixfacilities.app")
                .containsEntry("apns-push-type", "alert")
                .containsEntry("apns-collapse-id", "ticket-" + ticketId);
        assertThat(sent.body().at("/aps/alert/title").asText()).isEqualTo("New Centrix ticket");
        assertThat(sent.body().at("/aps/alert/body").asText()).isEqualTo("Ticket #" + ticketId + ": Lifts");
        assertThat(sent.body().get("ticketId").asText()).isEqualTo(String.valueOf(ticketId));
        assertThat(sent.body().toString()).doesNotContain("Lift stuck", "5550101");
    }

    @Test
    void aDevelopmentBuildIsMovedToTheSandbox() throws Exception {
        User admin = admin();
        String phone = "dev-" + UUID.randomUUID();
        call(signIn(admin), POST, "/api/push-devices", Map.of("token", phone, "platform", "ios"))
                .andExpect(status().isNoContent());

        openTicket(signIn(customer()));
        await().until(() -> !sentTo(phone).isEmpty());
        assertThat(sentTo(phone)).extracting(Sent::server).containsExactly("sandbox");
        await().untilAsserted(() -> assertThat(devices.devicesOf(admin.getId()))
                .containsExactly(new PushDevice(phone, PushService.APNS_SANDBOX)));

        SENT.clear();
        openTicket(signIn(customer()));
        await().until(() -> !sentTo(phone).isEmpty());
        assertThat(sentTo(phone)).extracting(Sent::server).containsExactly("sandbox");
    }

    @Test
    void anIPhoneWithoutTheAppIsForgotten() throws Exception {
        User admin = admin();
        devices.register(admin.getId(), "gone-" + UUID.randomUUID(), PushService.APNS);

        openTicket(signIn(customer()));

        await().untilAsserted(() -> assertThat(devices.tokensOf(admin.getId())).isEmpty());
    }

    @Test
    void phonesWithoutAPlatformAreAndroid() throws Exception {
        User customer = customer();
        call(signIn(customer), POST, "/api/push-devices", Map.of("token", "android-phone-" + UUID.randomUUID()))
                .andExpect(status().isNoContent());

        assertThat(devices.devicesOf(customer.getId())).extracting(PushDevice::service)
                .containsExactly(PushService.FIREBASE);
    }

    @Test
    void registeringAgainCorrectsTheServiceButKeepsTheSandbox() {
        User customer = customer();
        String phone = "iphone-" + UUID.randomUUID();
        devices.register(customer.getId(), phone, PushService.FIREBASE);
        devices.register(customer.getId(), phone, PushService.APNS);
        assertThat(devices.devicesOf(customer.getId())).containsExactly(new PushDevice(phone, PushService.APNS));

        devices.moveToSandbox(phone);
        devices.register(customer.getId(), phone, PushService.APNS);
        assertThat(devices.devicesOf(customer.getId())).containsExactly(new PushDevice(phone, PushService.APNS_SANDBOX));
    }

    @Test
    void anUnknownPlatformIsRefused() throws Exception {
        call(signIn(customer()), POST, "/api/push-devices", Map.of("token", "phone", "platform", "windows"))
                .andExpect(status().isBadRequest());
    }

    private String register(RequestPostProcessor session) throws Exception {
        String token = "iphone-" + UUID.randomUUID();
        call(session, POST, "/api/push-devices", Map.of("token", token, "platform", "ios"))
                .andExpect(status().isNoContent());
        return token;
    }

    private long openTicket(RequestPostProcessor customer) throws Exception {
        return body(call(customer, POST, "/api/tickets", Map.of(
                "serviceName", "Lifts", "requestDetails", "Lift stuck", "requesterPhone", "5550101"))
                .andExpect(status().is2xxSuccessful())).get("id").asLong();
    }

    private static List<Sent> sentTo(String phone) {
        return SENT.stream().filter(sent -> sent.token().equals(phone)).toList();
    }

    private record Sent(String server, String token, Map<String, String> headers, JsonNode body) {
    }

    /**
     * Production calls tokens starting with dev- bad device tokens, as Apple does for development builds, and
     * tokens starting with gone- unregistered. The sandbox accepts everything except gone- tokens.
     */
    private static HttpServer startApple() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            for (String name : List.of("production", "sandbox")) {
                server.createContext("/" + name + "/3/device/", exchange -> {
                    String token = exchange.getRequestURI().getPath().substring(("/" + name + "/3/device/").length());
                    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                    if (!signedByTheKey(exchange.getRequestHeaders().getFirst("authorization"))) {
                        reply(exchange, 403, "{\"reason\":\"InvalidProviderToken\"}");
                    } else if (token.startsWith("gone-")) {
                        reply(exchange, 410, "{\"reason\":\"Unregistered\"}");
                    } else if (name.equals("production") && token.startsWith("dev-")) {
                        reply(exchange, 400, "{\"reason\":\"BadDeviceToken\"}");
                    } else {
                        Map<String, String> headers = Map.of(
                                "apns-topic", exchange.getRequestHeaders().getFirst("apns-topic"),
                                "apns-push-type", exchange.getRequestHeaders().getFirst("apns-push-type"),
                                "apns-collapse-id", exchange.getRequestHeaders().getFirst("apns-collapse-id"));
                        SENT.add(new Sent(name, token, headers, JSON.readTree(body)));
                        reply(exchange, 200, "");
                    }
                });
            }
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static boolean signedByTheKey(String authorization) {
        if (authorization == null || !authorization.startsWith("bearer ")) {
            return false;
        }
        try {
            Jws<Claims> token = Jwts.parser().verifyWith(KEY.getPublic()).build()
                    .parseSignedClaims(authorization.substring(7));
            return KEY_ID.equals(token.getHeader().getKeyId()) && TEAM_ID.equals(token.getPayload().getIssuer());
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }
}
