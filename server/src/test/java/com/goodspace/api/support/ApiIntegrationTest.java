package com.goodspace.api.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.AccountType;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRepository;
import com.goodspace.api.user.UserRole;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Runs the whole API, including the real security filter chain and Flyway migrations, against a throwaway
 * PostgreSQL that is started for the test run. It never connects to the developer's own database.
 *
 * <p>Data is not cleared between tests, so each test creates its own accounts and tickets.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class ApiIntegrationTest {
    protected static final String PASSWORD = "correct-horse-battery";
    protected static final String JWT_SECRET = "test-only-signing-key-that-is-long-enough";
    /** Sends a request without any credentials. */
    protected static final RequestPostProcessor ANONYMOUS = request -> request;

    private static final EmbeddedPostgres POSTGRES = startPostgres();

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    protected UserRepository users;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("app.jwt.secret", () -> JWT_SECRET);
        registry.add("centrix.invoice-storage-dir",
                () -> Path.of(System.getProperty("java.io.tmpdir"), "centrix-test-uploads").toString());
    }

    // How a session is carried is known only to the next two methods. If sign-in moves from a bearer token
    // to a cookie, change them and the tests keep working.

    /** Attaches the session that a successful sign-in or sign-up response handed to the client. */
    protected RequestPostProcessor sessionFrom(MvcResult signInResult) throws Exception {
        return sessionWithToken(body(signInResult).path("token").asText());
    }

    /** Attaches an arbitrary token in the place where the API looks for one. */
    protected static RequestPostProcessor sessionWithToken(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }

    protected ResultActions attemptSignIn(String email, String password) throws Exception {
        return call(ANONYMOUS, HttpMethod.POST, "/api/auth/login", Map.of("email", email, "password", password));
    }

    /** Signs in through the real login endpoint. */
    protected RequestPostProcessor signIn(User user) throws Exception {
        return sessionFrom(attemptSignIn(user.getEmail(), PASSWORD).andExpect(status().isOk()).andReturn());
    }

    // Every request goes through one of the two call methods, so anything all requests need can be added here.
    // If that is a CSRF token, send a valid one: otherwise the permission tests would pass on the CSRF refusal.

    protected ResultActions call(RequestPostProcessor session, HttpMethod method, String path) throws Exception {
        return mvc.perform(request(method, path).with(session));
    }

    protected ResultActions call(RequestPostProcessor session, HttpMethod method, String path, Object body)
            throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
        return mvc.perform(builder.with(session));
    }

    protected JsonNode body(ResultActions result) throws Exception {
        return body(result.andReturn());
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    protected User customer() {
        return users.saveAndFlush(new User("Customer", uniqueEmail("customer"), passwordEncoder.encode(PASSWORD),
                AccountType.RESIDENTIAL_COMMUNITY, "Cedar Grove", "123 Main Street"));
    }

    protected User employee() {
        return staff(UserRole.EMPLOYEE, AccountStatus.APPROVED);
    }

    protected User admin() {
        return staff(UserRole.ADMIN, AccountStatus.APPROVED);
    }

    protected User superAdmin() {
        return staff(UserRole.SUPER_ADMIN, AccountStatus.APPROVED);
    }

    protected User staff(UserRole role, AccountStatus accountStatus) {
        User user = User.employee(role.name(), uniqueEmail(role.name().toLowerCase()),
                passwordEncoder.encode(PASSWORD), "5550100");
        user.setRole(role);
        user.setAccountStatus(accountStatus);
        return users.saveAndFlush(user);
    }

    protected static String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID() + "@centrix.test";
    }

    private static EmbeddedPostgres startPostgres() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not start the test PostgreSQL.", exception);
        }
    }
}
