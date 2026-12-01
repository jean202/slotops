package com.jean325.slotops.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * An access token issued before the account was suspended is still
 * cryptographically valid until it expires. The membership check must look at
 * the account status, so a suspended or inactive user is cut off on the next
 * request instead of keeping operator access until the token expires.
 * User 2002 is the OWNER of org 2002 (see two-orgs.sql).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql({"/sql/clean.sql", "/sql/two-orgs.sql"})
class SuspendedUserAccessTest {

    private static final String LOCATION_UPDATE = "{ \"name\": \"Renamed\" }";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtTokenProvider tokenProvider;

    private String token;

    @BeforeEach
    void issueTokenWhileActive() {
        token = tokenProvider.generateAccessToken(2002L, "beta@example.com");
    }

    static Stream<Arguments> ownOrgEndpoints() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "/organizations/2002/locations", null),
                Arguments.of(HttpMethod.PUT, "/organizations/2002/locations/2002", LOCATION_UPDATE),
                Arguments.of(HttpMethod.GET, "/api/v1/organizations/2002/reservations", null),
                Arguments.of(HttpMethod.GET, "/api/v1/organizations/2002/dashboard/summary", null),
                Arguments.of(HttpMethod.GET, "/organizations/2002", null),
                Arguments.of(HttpMethod.GET, "/organizations/2002/members", null),
                Arguments.of(HttpMethod.POST, "/organizations/2002/members",
                        "{ \"userId\": 2001, \"role\": \"STAFF\" }"),
                Arguments.of(HttpMethod.GET, "/organizations", null),
                Arguments.of(HttpMethod.POST, "/organizations",
                        "{ \"name\": \"Evasion\", \"slug\": \"evasion\" }"));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("ownOrgEndpoints")
    void suspendedUserIsCutOffDespiteValidToken(HttpMethod method, String path, String body) throws Exception {
        setStatus("SUSPENDED");

        mockMvc.perform(call(method, path, body)).andExpect(status().isForbidden());

        assertThat(jdbcTemplate.queryForObject(
                "select name from locations where id = 2002", String.class)).isEqualTo("Beta Studio");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from organization_members", Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from organizations", Integer.class)).isEqualTo(2);
    }

    @Test
    void inactiveUserIsCutOffToo() throws Exception {
        setStatus("INACTIVE");

        mockMvc.perform(call(HttpMethod.GET, "/organizations/2002/locations", null))
                .andExpect(status().isForbidden());
    }

    @Test
    void activeUserKeepsAccess() throws Exception {
        mockMvc.perform(call(HttpMethod.GET, "/organizations/2002/locations", null))
                .andExpect(status().isOk());
        mockMvc.perform(call(HttpMethod.GET, "/organizations", null))
                .andExpect(status().isOk());
    }

    @Test
    void reactivatedUserRegainsAccessWithSameToken() throws Exception {
        setStatus("SUSPENDED");
        mockMvc.perform(call(HttpMethod.GET, "/organizations/2002/locations", null))
                .andExpect(status().isForbidden());

        setStatus("ACTIVE");
        mockMvc.perform(call(HttpMethod.GET, "/organizations/2002/locations", null))
                .andExpect(status().isOk());
    }

    private void setStatus(String status) {
        jdbcTemplate.update("update users set status = ? where id = 2002", status);
    }

    private MockHttpServletRequestBuilder call(HttpMethod method, String path, String body) {
        MockHttpServletRequestBuilder builder = method == HttpMethod.GET
                ? get(path)
                : request(method, path);
        builder.header("Authorization", "Bearer " + token);
        if (body != null) {
            builder.contentType("application/json").content(body);
        }
        return builder;
    }
}
