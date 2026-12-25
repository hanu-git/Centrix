package com.goodspace.api.auth;

import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goodspace.api.support.ApiIntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PasswordResetWithoutMailTest extends ApiIntegrationTest {
    @Test
    void saysThatResetIsUnavailableWhateverTheAddress() throws Exception {
        for (String email : new String[] {customer().getEmail(), uniqueEmail("nobody")}) {
            call(ANONYMOUS, POST, "/api/auth/password-reset/code", Map.of("email", email))
                    .andExpect(status().isServiceUnavailable());
        }
    }
}
