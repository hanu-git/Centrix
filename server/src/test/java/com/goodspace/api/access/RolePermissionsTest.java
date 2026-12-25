package com.goodspace.api.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goodspace.api.support.ApiIntegrationTest;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.User;
import com.goodspace.api.user.UserRole;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class RolePermissionsTest extends ApiIntegrationTest {
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        // path, then the expected status for: customer, employee, admin, super admin, pending employee
        "/api/users/me,                         200, 200, 200, 200, 200",
        "/api/tickets/mine,                     200, 403, 403, 403, 403",
        "/api/customer/invoices,                200, 403, 403, 403, 403",
        "/api/employee/tickets,                 403, 200, 200, 200, 403",
        "/api/employee/attendance/mine,         403, 200, 200, 200, 403",
        "/api/admin/dashboard,                  403, 403, 200, 200, 403",
        "/api/admin/tickets,                    403, 403, 200, 200, 403",
        "/api/admin/employees,                  403, 403, 200, 200, 403",
        "/api/admin/attendance,                 403, 403, 200, 200, 403",
        "/api/admin/notifications,              403, 403, 200, 200, 403",
        "/api/admin/invoices,                   403, 403, 200, 200, 403",
        "/api/admin/invoices/customers,         403, 403, 200, 200, 403",
    })
    void eachRoleReachesOnlyItsOwnPages(
            String path, int customer, int employee, int admin, int superAdmin, int pending) throws Exception {
        call(signIn(customer()), GET, path).andExpect(status().is(customer));
        call(signIn(employee()), GET, path).andExpect(status().is(employee));
        call(signIn(admin()), GET, path).andExpect(status().is(admin));
        call(signIn(superAdmin()), GET, path).andExpect(status().is(superAdmin));
        call(signIn(pendingEmployee()), GET, path).andExpect(status().is(pending));
    }

    /** Reads the endpoints from the running application, so endpoints added later are covered too. */
    @Test
    void everyEndpointRefusesTheRolesItIsNotFor() throws Exception {
        RequestPostProcessor customer = signIn(customer());
        RequestPostProcessor employee = signIn(employee());
        RequestPostProcessor admin = signIn(admin());
        RequestPostProcessor superAdmin = signIn(superAdmin());
        RequestPostProcessor pending = signIn(pendingEmployee());

        assertRefused("/api/admin/", customer, employee, pending);
        assertRefused("/api/employee/", customer, pending);
        assertRefused("/api/tickets", employee, admin, superAdmin, pending);
        assertRefused("/api/customer/", employee, admin, superAdmin, pending);
    }

    @Test
    void everyEndpointExceptSignInRequiresASession() throws Exception {
        List<Endpoint> endpoints = endpoints("/api/").stream()
                .filter(endpoint -> !endpoint.path().startsWith("/api/auth/"))
                .toList();
        assertThat(endpoints).isNotEmpty();
        for (Endpoint endpoint : endpoints) {
            assertThat(statusOf(ANONYMOUS, endpoint)).as("anonymous %s", endpoint).isIn(401, 403);
        }
    }

    @Test
    void adminCannotChangeTheirOwnRole() throws Exception {
        User admin = admin();

        changeRole(signIn(admin), admin, UserRole.SUPER_ADMIN, 403);

        assertThat(roleOf(admin)).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void adminCannotDemoteASuperAdminOrTurnACustomerIntoStaff() throws Exception {
        RequestPostProcessor admin = signIn(admin());
        User superAdmin = superAdmin();
        User customer = customer();

        changeRole(admin, superAdmin, UserRole.EMPLOYEE, 404);
        changeRole(admin, customer, UserRole.ADMIN, 404);
        changeRole(signIn(superAdmin), customer, UserRole.SUPER_ADMIN, 404);

        assertThat(roleOf(superAdmin)).isEqualTo(UserRole.SUPER_ADMIN);
        assertThat(roleOf(customer)).isEqualTo(UserRole.CUSTOMER);
    }

    @Test
    void demotedAdminLosesAccessWithoutSigningOut() throws Exception {
        User demoted = admin();
        RequestPostProcessor session = signIn(demoted);
        call(session, GET, "/api/admin/tickets").andExpect(status().isOk());

        changeRole(signIn(superAdmin()), demoted, UserRole.EMPLOYEE, 200);

        call(session, GET, "/api/admin/tickets").andExpect(status().isForbidden());
    }

    @Test
    void employeeCannotApproveAnotherEmployee() throws Exception {
        User pending = pendingEmployee();

        call(signIn(employee()), POST, "/api/admin/employees/" + pending.getId() + "/approve")
                .andExpect(status().isForbidden());

        assertThat(users.findById(pending.getId()).orElseThrow().getAccountStatus())
                .isEqualTo(AccountStatus.PENDING);
    }

    private void assertRefused(String prefix, RequestPostProcessor... sessions) throws Exception {
        List<Endpoint> endpoints = endpoints(prefix);
        assertThat(endpoints).as("endpoints under %s", prefix).isNotEmpty();
        for (Endpoint endpoint : endpoints) {
            for (int index = 0; index < sessions.length; index++) {
                assertThat(statusOf(sessions[index], endpoint))
                        .as("%s as session #%d", endpoint, index)
                        .isEqualTo(403);
            }
        }
    }

    private int statusOf(RequestPostProcessor session, Endpoint endpoint) throws Exception {
        return call(session, endpoint.method(), endpoint.path()).andReturn().getResponse().getStatus();
    }

    private List<Endpoint> endpoints(String prefix) {
        List<Endpoint> endpoints = new ArrayList<>();
        mappings.getHandlerMethods().keySet().forEach(mapping -> mapping.getPatternValues().stream()
                .filter(pattern -> pattern.startsWith(prefix))
                .forEach(pattern -> {
                    assertThat(mapping.getMethodsCondition().getMethods()).as(pattern).isNotEmpty();
                    // No record has id 0, so a request that wrongly gets past security answers 404, not 403.
                    mapping.getMethodsCondition().getMethods().forEach(method -> endpoints.add(
                            new Endpoint(method.asHttpMethod(), pattern.replaceAll("\\{[^}]+}", "0"))));
                }));
        return endpoints;
    }

    private void changeRole(RequestPostProcessor session, User target, UserRole role, int expected)
            throws Exception {
        call(session, PUT, "/api/admin/employees/" + target.getId() + "/role", Map.of("role", role))
                .andExpect(status().is(expected));
    }

    private UserRole roleOf(User user) {
        return users.findById(user.getId()).orElseThrow().getRole();
    }

    private User pendingEmployee() {
        return staff(UserRole.EMPLOYEE, AccountStatus.PENDING);
    }

    private record Endpoint(HttpMethod method, String path) {
    }
}
