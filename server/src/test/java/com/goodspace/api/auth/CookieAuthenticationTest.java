package com.goodspace.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goodspace.api.config.AllowedOrigins;
import com.goodspace.api.config.SecurityConfig;
import com.goodspace.api.user.AccountType;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserController;
import com.goodspace.api.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Runs the real security filters with production settings. Only the database is replaced. */
@WebMvcTest({AuthController.class, UserController.class})
@Import({SecurityConfig.class, AllowedOrigins.class, SessionCookie.class, JwtService.class, AuthService.class})
@ActiveProfiles("production")
@TestPropertySource(properties = {
        "app.jwt.secret=test-only-secret-that-is-at-least-32-bytes",
        "app.cors.allowed-origins=https://app.example.com"})
class CookieAuthenticationTest {
    private static final String SESSION = "__Host-centrix-session";
    private static final String CSRF = "__Host-centrix-csrf";
    private static final String EMAIL = "sam@example.com";
    private static final String CREDENTIALS = "{\"email\":\"sam@example.com\",\"password\":\"correct-password\"}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private UserRepository users;

    private String csrfToken;
    private Cookie csrfCookie;

    @BeforeEach
    void setUp() throws Exception {
        User user = new User("Sam", EMAIL, passwordEncoder.encode("correct-password"),
                AccountType.RESIDENTIAL_COMMUNITY, "Cedar Grove", "123 Main Street");
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(users.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MvcResult csrf = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly(CSRF, true))
                .andExpect(cookie().secure(CSRF, true))
                .andReturn();
        csrfToken = JsonPath.read(csrf.getResponse().getContentAsString(), "$.token");
        csrfCookie = csrf.getResponse().getCookie(CSRF);
    }

    @Test
    void loginSetsAHardenedCookieAndKeepsTheTokenOutOfTheBody() throws Exception {
        MvcResult result = mvc.perform(withCsrf(post("/api/auth/login")).content(CREDENTIALS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(containsString(SESSION + "="),
                        containsString("Path=/"), containsString("Max-Age=43200"), containsString("Secure"),
                        containsString("HttpOnly"), containsString("SameSite=Strict"))))
                .andReturn();

        Cookie session = result.getResponse().getCookie(SESSION);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(session.getValue());
        mvc.perform(get("/api/users/me").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL));
    }

    @Test
    void signupAlsoSignsInWithTheCookie() throws Exception {
        mvc.perform(withCsrf(post("/api/auth/signup")).content("""
                        {"name":"Ann","email":"ann@example.com","password":"correct-password",
                         "accountType":"CORPORATE","propertyName":"Tower","propertyAddress":"1 High Street"}"""))
                .andExpect(status().isCreated())
                .andExpect(cookie().exists(SESSION))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void failedLoginSetsNoSession() throws Exception {
        mvc.perform(withCsrf(post("/api/auth/login")).content(CREDENTIALS.replace("correct", "incorrect")))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().doesNotExist(SESSION));
    }

    @Test
    void tokensAreAcceptedOnlyFromAValidCookie() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/me").cookie(new Cookie(SESSION, "forged"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + jwtService.createToken(EMAIL, 0)))
                .andExpect(status().isForbidden());
    }

    @Test
    void writesNeedTheCsrfTokenEvenWithAValidSession() throws Exception {
        String details = "{\"accountType\":\"CORPORATE\",\"propertyName\":\"Tower\",\"propertyAddress\":\"1 High Street\"}";

        mvc.perform(put("/api/users/me/property-details").cookie(session(), csrfCookie)
                        .contentType(MediaType.APPLICATION_JSON).content(details))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
        mvc.perform(withCsrf(put("/api/users/me/property-details")).cookie(session()).content(details))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propertyName").value("Tower"));
    }

    @Test
    void authenticatedRequestsKeepTheCsrfCookie() throws Exception {
        mvc.perform(get("/api/users/me").cookie(session(), csrfCookie))
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist(CSRF));
    }

    @Test
    void loginNeedsTheCsrfToken() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(CREDENTIALS))
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(SESSION));
    }

    @Test
    void logoutClearsTheCookie() throws Exception {
        mvc.perform(withCsrf(post("/api/auth/logout")).cookie(session()))
                .andExpect(status().isNoContent())
                .andExpect(cookie().value(SESSION, ""))
                .andExpect(cookie().maxAge(SESSION, 0))
                .andExpect(cookie().secure(SESSION, true));
    }

    @Test
    void onlyTheConfiguredOriginMaySendCredentials() throws Exception {
        mvc.perform(preflight("https://app.example.com"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://app.example.com"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
        for (String origin : new String[] {"https://evil.example.net", "http://localhost:5173"}) {
            mvc.perform(preflight(origin))
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        }
    }

    private Cookie session() {
        return new Cookie(SESSION, jwtService.createToken(EMAIL, 0));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) {
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken).contentType(MediaType.APPLICATION_JSON);
    }

    private static MockHttpServletRequestBuilder preflight(String origin) {
        return options("/api/auth/login")
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,x-xsrf-token");
    }
}
