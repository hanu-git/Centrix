package com.goodspace.api.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRole;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/** Runs db/manual/create-first-admin.sql the way its instructions say to. */
class FirstAdminScriptTest extends ApiIntegrationTest {
    private static final String EMAIL_SETTING = "admin_email TEXT := ''";

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void makesAnEmployeeTheFirstSuperAdmin() throws Exception {
        User employee = staff(UserRole.EMPLOYEE, AccountStatus.PENDING);

        runScriptFor(employee.getEmail());

        User promoted = users.findById(employee.getId()).orElseThrow();
        assertThat(promoted.getRole()).isEqualTo(UserRole.SUPER_ADMIN);
        assertThat(promoted.getAccountStatus()).isEqualTo(AccountStatus.APPROVED);
    }

    @Test
    void refusesACustomer() {
        User customer = customer();

        assertThatThrownBy(() -> runScriptFor(customer.getEmail()))
                .hasMessageContaining("Only employees can be super admins");

        assertThat(users.findById(customer.getId()).orElseThrow().getRole()).isEqualTo(UserRole.CUSTOMER);
    }

    @Test
    void refusesAnUnknownEmail() {
        assertThatThrownBy(() -> runScriptFor(uniqueEmail("nobody"))).hasMessageContaining("No account uses");
    }

    private void runScriptFor(String email) throws IOException {
        String script = new ClassPathResource("db/manual/create-first-admin.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(script).contains(EMAIL_SETTING);
        jdbc.execute(script.replace(EMAIL_SETTING, "admin_email TEXT := '" + email + "'"));
    }
}
