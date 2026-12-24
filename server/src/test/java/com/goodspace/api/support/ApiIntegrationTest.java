package com.goodspace.api.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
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
@ActiveProfiles("local")
public abstract class ApiIntegrationTest {
    protected static final String PASSWORD = "correct-horse-battery";
    protected static final String JWT_SECRET = "test-only-signing-key-that-is-long-enough";
    protected static final String SESSION_COOKIE = "centrix-session";
    private static final String CSRF_COOKIE = "centrix-csrf";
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

    private String csrfToken;
    private Cookie csrfCookie;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("app.jwt.secret", () -> JWT_SECRET);
        registry.add("centrix.invoice-storage-dir",
                () -> Path.of(System.getProperty("java.io.tmpdir"), "centrix-test-uploads").toString());
    }

    /** Attaches the session cookie that a successful sign-in or sign-up response set. */
    protected RequestPostProcessor sessionFrom(MvcResult signInResult) {
        Cookie cookie = signInResult.getResponse().getCookie(SESSION_COOKIE);
        assertThat(cookie).as("session cookie").isNotNull();
        return sessionWithToken(cookie.getValue());
    }

    /** Attaches an arbitrary token in the place where the API looks for one. */
    protected static RequestPostProcessor sessionWithToken(String token) {
        return request -> {
            List<Cookie> cookies = new ArrayList<>();
            if (request.getCookies() != null) {
                cookies.addAll(List.of(request.getCookies()));
            }
            cookies.add(new Cookie(SESSION_COOKIE, token));
            request.setCookies(cookies.toArray(Cookie[]::new));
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

    protected ResultActions call(RequestPostProcessor session, HttpMethod method, String path) throws Exception {
        return perform(session, request(method, path));
    }

    protected ResultActions call(RequestPostProcessor session, HttpMethod method, String path, Object body)
            throws Exception {
        return perform(session, request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    /**
     * Sends every request with a valid CSRF token, and fails if the API still refuses it over CSRF. That refusal
     * is also a 403, so without this check the permission tests could pass for the wrong reason.
     */
    private ResultActions perform(RequestPostProcessor session, MockHttpServletRequestBuilder builder)
            throws Exception {
        if (csrfCookie == null) {
            MvcResult csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
            csrfToken = body(csrf).get("token").asText();
            csrfCookie = csrf.getResponse().getCookie(CSRF_COOKIE);
        }
        ResultActions result = mvc.perform(builder.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken).with(session));
        assertThat(result.andReturn().getResponse().getContentAsString()).doesNotContain("CSRF_TOKEN_INVALID");
        return result;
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
