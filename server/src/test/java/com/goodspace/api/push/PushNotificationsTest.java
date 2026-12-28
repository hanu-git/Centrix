package com.goodspace.api.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.user.User;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Runs ticket events against a real database and a fake Firebase. */
class PushNotificationsTest extends ApiIntegrationTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final KeyPair KEY = Jwts.SIG.RS256.keyPair().build();
    private static final List<JsonNode> SENT = new CopyOnWriteArrayList<>();
    private static final HttpServer FIREBASE = startFirebase();
    private static final String FIREBASE_URL = "http://127.0.0.1:" + FIREBASE.getAddress().getPort();

    @Autowired
    private PushDevices devices;

    @DynamicPropertySource
    static void pushProperties(DynamicPropertyRegistry registry) {
        registry.add("centrix.push.firebase-url", () -> FIREBASE_URL);
        registry.add("centrix.push.firebase-credentials", PushNotificationsTest::credentials);
    }

    @AfterAll
    static void stopFirebase() {
        FIREBASE.stop(0);
    }

    @Test
    void ticketEventsReachThePhonesOfThePeopleInvolved() throws Exception {
        User employee = employee();
        RequestPostProcessor customer = signIn(customer());
        RequestPostProcessor admin = signIn(admin());
        String customerPhone = register(customer);
        String employeePhone = register(signIn(employee));
        String adminPhone = register(admin);

        long ticketId = openTicket(customer);
        await().until(() -> !sentTo(adminPhone).isEmpty());
        call(admin, POST, "/api/admin/tickets/" + ticketId + "/assign", Map.of("employeeId", employee.getId()))
                .andExpect(status().isOk());
        await().until(() -> !sentTo(employeePhone).isEmpty() && !sentTo(customerPhone).isEmpty());

        assertThat(sentTo(adminPhone)).extracting(PushNotificationsTest::title).containsExactly("New Centrix ticket");
        assertThat(sentTo(customerPhone)).extracting(PushNotificationsTest::title)
                .containsExactly("Centrix request assigned");
        JsonNode message = sentTo(employeePhone).get(0);
        assertThat(title(message)).isEqualTo("Centrix ticket assigned");
        assertThat(message.at("/notification/body").asText()).isEqualTo("Ticket #" + ticketId + ": Lifts");
        assertThat(message.at("/data/ticketId").asText()).isEqualTo(String.valueOf(ticketId));
        assertThat(message.toString()).doesNotContain("Lift stuck", "5550101", "123 Main Street");
    }

    @Test
    void statusChangesReachAdminsButNotTheAdminWhoMadeThem() throws Exception {
        User employee = employee();
        RequestPostProcessor employeeSession = signIn(employee);
        RequestPostProcessor customer = signIn(customer());
        RequestPostProcessor admin = signIn(admin());
        RequestPostProcessor otherAdmin = signIn(admin());
        String adminPhone = register(admin);
        String otherAdminPhone = register(otherAdmin);
        long ticketId = openTicket(customer);
        call(admin, POST, "/api/admin/tickets/" + ticketId + "/assign", Map.of("employeeId", employee.getId()))
                .andExpect(status().isOk());

        call(employeeSession, PATCH, "/api/employee/tickets/" + ticketId + "/status", Map.of("status", "IN_PROGRESS"))
                .andExpect(status().isOk());
        await().until(() -> titles(adminPhone).contains("Centrix ticket in progress")
                && titles(otherAdminPhone).contains("Centrix ticket in progress"));

        call(admin, PATCH, "/api/admin/tickets/" + ticketId + "/status", Map.of("status", "COMPLETED"))
                .andExpect(status().isOk());
        await().until(() -> titles(otherAdminPhone).contains("Centrix ticket completed"));
        assertThat(titles(adminPhone)).doesNotContain("Centrix ticket completed");

        call(customer, POST, "/api/tickets/" + ticketId + "/completion",
                Map.of("action", "REOPENED", "feedback", "Still broken"))
                .andExpect(status().is2xxSuccessful());
        await().until(() -> titles(adminPhone).contains("Centrix ticket reopened"));
    }

    private static List<String> titles(String phone) {
        return sentTo(phone).stream().map(PushNotificationsTest::title).toList();
    }

    @Test
    void aPhoneFollowsWhoeverSignedInLastAndStopsAtSignOut() throws Exception {
        User first = customer();
        User second = customer();
        String phone = register(signIn(first));
        call(signIn(second), POST, "/api/push-devices", Map.of("token", phone)).andExpect(status().isNoContent());
        assertThat(devices.tokensOf(first.getId())).isEmpty();
        assertThat(devices.tokensOf(second.getId())).containsExactly(phone);

        call(signIn(first), POST, "/api/push-devices/remove", Map.of("token", phone)).andExpect(status().isNoContent());
        assertThat(devices.tokensOf(second.getId())).as("only the owner can remove it").containsExactly(phone);
        call(signIn(second), POST, "/api/push-devices/remove", Map.of("token", phone)).andExpect(status().isNoContent());
        assertThat(devices.tokensOf(second.getId())).isEmpty();
    }

    @Test
    void aPhoneWithoutTheAppIsForgotten() throws Exception {
        User admin = admin();
        String gone = "gone-" + UUID.randomUUID();
        devices.register(admin.getId(), gone, PushService.FIREBASE);

        openTicket(signIn(customer()));

        await().untilAsserted(() -> assertThat(devices.tokensOf(admin.getId())).isEmpty());
    }

    @Test
    void deletingTheAccountForgetsItsPhones() throws Exception {
        User customer = customer();
        RequestPostProcessor session = signIn(customer);
        register(session);

        call(session, POST, "/api/users/me/delete", Map.of("password", PASSWORD)).andExpect(status().isNoContent());

        assertThat(devices.tokensOf(customer.getId())).isEmpty();
    }

    @Test
    void onlyTheMostRecentPhonesAreKept() {
        User customer = customer();
        List<String> phones = IntStream.range(0, 12).mapToObj(i -> i + "-" + UUID.randomUUID()).toList();
        phones.forEach(phone -> devices.register(customer.getId(), phone, PushService.FIREBASE));

        assertThat(devices.tokensOf(customer.getId())).containsExactlyInAnyOrderElementsOf(phones.subList(2, 12));
    }

    @Test
    void registeringNeedsASignIn() throws Exception {
        call(ANONYMOUS, POST, "/api/push-devices", Map.of("token", "phone")).andExpect(status().isForbidden());
    }

    private String register(RequestPostProcessor session) throws Exception {
        String token = "phone-" + UUID.randomUUID();
        call(session, POST, "/api/push-devices", Map.of("token", token)).andExpect(status().isNoContent());
        return token;
    }

    private long openTicket(RequestPostProcessor customer) throws Exception {
        return body(call(customer, POST, "/api/tickets", Map.of(
                "serviceName", "Lifts", "requestDetails", "Lift stuck", "requesterPhone", "5550101"))
                .andExpect(status().is2xxSuccessful())).get("id").asLong();
    }

    private static List<JsonNode> sentTo(String phone) {
        return SENT.stream().filter(message -> message.get("token").asText().equals(phone)).toList();
    }

    private static String title(JsonNode message) {
        return message.at("/notification/title").asText();
    }

    private static String credentials() {
        String key = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(KEY.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----\n";
        return JSON.createObjectNode().put("project_id", "centrix-test").put("client_email", "sender@centrix.test")
                .put("token_uri", FIREBASE_URL + "/token").put("private_key", key).toString();
    }

    private static HttpServer startFirebase() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/token", exchange -> {
                String form = URLDecoder.decode(read(exchange), StandardCharsets.UTF_8);
                // Throws, and so fails the request, unless the assertion was signed with the service account's key.
                Claims claims = Jwts.parser().verifyWith(KEY.getPublic()).build()
                        .parseSignedClaims(form.substring(form.indexOf("assertion=") + 10)).getPayload();
                boolean valid = "sender@centrix.test".equals(claims.getIssuer())
                        && "https://www.googleapis.com/auth/firebase.messaging".equals(claims.get("scope"));
                reply(exchange, valid ? 200 : 400, "{\"access_token\":\"access\",\"expires_in\":3600}");
            });
            server.createContext("/v1/projects/centrix-test/messages:send", exchange -> {
                JsonNode message = JSON.readTree(read(exchange)).get("message");
                if (!"Bearer access".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    reply(exchange, 401, "{}");
                } else if (message.get("token").asText().startsWith("gone-")) {
                    reply(exchange, 404, "{\"error\":{\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}");
                } else {
                    SENT.add(message);
                    reply(exchange, 200, "{}");
                }
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String read(HttpExchange exchange) throws IOException {
        return new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
