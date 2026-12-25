package com.goodspace.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRole;
import io.jsonwebtoken.Jwts;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class SignInTest extends ApiIntegrationTest {
    private static final String ME = "/api/users/me";
    private static final long ONE_HOUR_MS = 3_600_000;

    @Test
    void correctPasswordSignsTheUserIn() throws Exception {
        User customer = customer();

        MvcResult result = attemptSignIn(customer.getEmail(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(customer.getEmail()))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain(customer.getPasswordHash());
        call(sessionFrom(result), GET, ME)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(customer.getEmail()));
        assertThat(users.findById(customer.getId()).orElseThrow().getLastLoginAt()).isNotNull();
    }

    @Test
    void emailIsNotCaseSensitive() throws Exception {
        User customer = customer();

        attemptSignIn(customer.getEmail().toUpperCase(Locale.ROOT), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(customer.getEmail()));
    }

    @Test
    void wrongPasswordAndUnknownEmailFailIdentically() throws Exception {
        MvcResult wrongPassword = attemptSignIn(customer().getEmail(), "not-the-password")
                .andExpect(status().isUnauthorized()).andReturn();
        MvcResult unknownEmail = attemptSignIn(uniqueEmail("nobody"), PASSWORD)
                .andExpect(status().isUnauthorized()).andReturn();

        assertThat(body(wrongPassword)).isEqualTo(body(unknownEmail));
        assertThat(wrongPassword.getResponse().getCookie(SESSION_COOKIE)).isNull();
    }

    @Test
    void malformedCredentialsAreRejected() throws Exception {
        attemptSignIn("not-an-email", PASSWORD).andExpect(status().isBadRequest());
        attemptSignIn(customer().getEmail(), "").andExpect(status().isBadRequest());
    }

    @Test
    void rejectedAccountCannotSignIn() throws Exception {
        User rejected = staff(UserRole.EMPLOYEE, AccountStatus.REJECTED);

        attemptSignIn(rejected.getEmail(), PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(cookie().doesNotExist(SESSION_COOKIE));
    }

    @Test
    void rejectingAnAccountEndsItsExistingSession() throws Exception {
        User employee = employee();
        RequestPostProcessor session = signIn(employee);
        call(session, GET, ME).andExpect(status().isOk());

        employee.setAccountStatus(AccountStatus.REJECTED);
        users.saveAndFlush(employee);

        call(session, GET, ME).andExpect(status().is4xxClientError());
    }

    @Test
    void customerSignupCannotChooseAStaffRole() throws Exception {
        String email = uniqueEmail("signup");
        Map<String, Object> request = new HashMap<>(customerSignup(email));
        request.put("role", "SUPER_ADMIN");
        request.put("accountStatus", "APPROVED");

        MvcResult result = call(ANONYMOUS, POST, "/api/auth/signup", request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn();

        assertThat(users.findByEmail(email).orElseThrow().getRole()).isEqualTo(UserRole.CUSTOMER);
        call(sessionFrom(result), GET, "/api/admin/dashboard").andExpect(status().isForbidden());
    }

    @Test
    void signupCannotTakeOverAnExistingAccount() throws Exception {
        User existing = customer();

        call(ANONYMOUS, POST, "/api/auth/signup", customerSignup(existing.getEmail().toUpperCase(Locale.ROOT)))
                .andExpect(status().isConflict());

        attemptSignIn(existing.getEmail(), PASSWORD).andExpect(status().isOk());
    }

    @Test
    void newEmployeeHasNoStaffAccessUntilAnAdminApproves() throws Exception {
        String email = uniqueEmail("new-employee");
        MvcResult signup = call(ANONYMOUS, POST, "/api/auth/employee-signup",
                Map.of("name", "New", "email", email, "password", PASSWORD, "phoneNumber", "5550101"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountStatus").value("PENDING"))
                .andReturn();
        RequestPostProcessor session = sessionFrom(signup);
        call(session, GET, "/api/employee/tickets").andExpect(status().isForbidden());

        long id = users.findByEmail(email).orElseThrow().getId();
        call(signIn(admin()), POST, "/api/admin/employees/" + id + "/approve").andExpect(status().isOk());

        call(session, GET, "/api/employee/tickets").andExpect(status().isOk());
    }

    @Test
    void tokensThatTheServerDidNotIssueOrThatExpiredAreRefused() throws Exception {
        String email = customer().getEmail();
        call(sessionWithToken(tokenService(JWT_SECRET, ONE_HOUR_MS).createToken(email, 0)), GET, ME)
                .andExpect(status().isOk());

        assertRefused(tokenService(JWT_SECRET, -ONE_HOUR_MS).createToken(email, 0));
        assertRefused(tokenService("some-other-signing-key-of-enough-length", ONE_HOUR_MS).createToken(email, 0));
        assertRefused(Jwts.builder().subject(email).compact()); // Unsigned, "alg": "none"
        assertRefused(tokenService(JWT_SECRET, ONE_HOUR_MS).createToken(uniqueEmail("deleted"), 0));
        assertRefused("not-a-token");
    }

    private void assertRefused(String token) throws Exception {
        assertThat(call(sessionWithToken(token), GET, ME).andReturn().getResponse().getStatus()).isIn(401, 403);
    }

    private static JwtService tokenService(String secret, long expirationMs) {
        return new JwtService(secret, expirationMs, new MockEnvironment());
    }

    private static Map<String, Object> customerSignup(String email) {
        return Map.of("name", "Sam", "email", email, "password", "another-password",
                "accountType", "CORPORATE", "propertyName", "Tower", "propertyAddress", "1 High Street");
    }
}
