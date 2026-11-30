package com.jean325.slotops.availability.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser
@Sql("/sql/clean.sql")
class AvailabilityControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                insert into users (id, email, password_hash, name, status, created_at, updated_at)
                values (1, 'member@example.com', 'x', 'Member', 'ACTIVE', current_timestamp, current_timestamp)
                """);
        jdbcTemplate.execute("""
                insert into users (id, email, password_hash, name, status, created_at, updated_at)
                values (2, 'outsider@example.com', 'x', 'Outsider', 'ACTIVE', current_timestamp, current_timestamp)
                """);
        jdbcTemplate.execute("""
                insert into organizations (id, name, slug, status, created_at, updated_at)
                values (1, 'Org', 'org', 'ACTIVE', current_timestamp, current_timestamp)
                """);
        jdbcTemplate.execute("""
                insert into organization_members (organization_id, user_id, role, joined_at, created_at, updated_at)
                values (1, 1, 'OWNER', current_timestamp, current_timestamp, current_timestamp)
                """);
        jdbcTemplate.execute("""
                insert into locations (id, organization_id, name, timezone, status, created_at, updated_at)
                values (1, 1, 'Studio', 'Asia/Seoul', 'ACTIVE', current_timestamp, current_timestamp)
                """);
        jdbcTemplate.execute("""
                insert into resources (
                    id, organization_id, location_id, resource_type, name, capacity,
                    slot_unit_minutes, min_booking_minutes, max_booking_minutes, buffer_minutes,
                    base_price, currency, status, created_at, updated_at
                ) values (
                    1, 1, 1, 'ROOM', 'Room', 4, 60, 60, 180, 0,
                    10000, 'KRW', 'ACTIVE', current_timestamp, current_timestamp
                )
                """);
    }

    @Test
    void createsAvailabilityRule() throws Exception {
        String body = """
                {
                  "dayOfWeek": 1,
                  "startTime": "09:00",
                  "endTime": "18:00",
                  "isOpen": true,
                  "leadTimeMinutes": 60
                }
                """;
        mockMvc.perform(post("/api/v1/organizations/1/resources/1/availability-rules")
                        .requestAttr("userId", 1L)
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.dayOfWeek").value(1))
                .andExpect(jsonPath("$.data.startTime").value("09:00:00"))
                .andExpect(jsonPath("$.data.isOpen").value(true));
    }

    @Test
    void listsAvailabilityRules() throws Exception {
        jdbcTemplate.execute("""
                insert into availability_rules (
                    resource_id, day_of_week, start_time, end_time, is_open,
                    lead_time_minutes, created_at, updated_at
                ) values (1, 2, '10:00', '17:00', true, 0, current_timestamp, current_timestamp)
                """);
        mockMvc.perform(get("/api/v1/organizations/1/resources/1/availability-rules")
                        .requestAttr("userId", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void createsBlackoutPeriod() throws Exception {
        String body = """
                {
                  "startAt": "2026-06-01T00:00:00+09:00",
                  "endAt": "2026-06-01T23:59:59+09:00",
                  "reason": "Holiday"
                }
                """;
        mockMvc.perform(post("/api/v1/organizations/1/resources/1/blackout-periods")
                        .requestAttr("userId", 1L)
                        .contentType("application/json").content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.reason").value("Holiday"));
    }

    @Test
    void rejectsNonMemberWithForbidden() throws Exception {
        String body = """
                {
                  "dayOfWeek": 1,
                  "startTime": "09:00",
                  "endTime": "18:00",
                  "isOpen": true,
                  "leadTimeMinutes": 60
                }
                """;
        mockMvc.perform(post("/api/v1/organizations/1/resources/1/availability-rules")
                        .requestAttr("userId", 2L)
                        .contentType("application/json").content(body))
                .andExpect(status().isForbidden());
    }

    // --- rule update / delete, blackout list / delete ---

    private static final String RULES = "/api/v1/organizations/1/resources/1/availability-rules";
    private static final String BLACKOUTS = "/api/v1/organizations/1/resources/1/blackout-periods";

    private void insertSecondResource() {
        jdbcTemplate.execute("""
                insert into resources (
                    id, organization_id, location_id, resource_type, name, capacity,
                    slot_unit_minutes, min_booking_minutes, max_booking_minutes, buffer_minutes,
                    base_price, currency, status, created_at, updated_at
                ) values (
                    2, 1, 1, 'ROOM', 'Other Room', 4, 60, 60, 180, 0,
                    10000, 'KRW', 'ACTIVE', current_timestamp, current_timestamp
                )
                """);
    }

    private void insertRule(long id, long resourceId) {
        jdbcTemplate.update("""
                insert into availability_rules (
                    id, resource_id, day_of_week, start_time, end_time, is_open,
                    lead_time_minutes, created_at, updated_at
                ) values (?, ?, 1, '09:00', '18:00', true, 0, current_timestamp, current_timestamp)
                """, id, resourceId);
    }

    private void insertBlackout(long id, long resourceId) {
        jdbcTemplate.update("""
                insert into blackout_periods (id, resource_id, start_at, end_at, reason, created_at)
                values (?, ?, TIMESTAMP WITH TIME ZONE '2026-06-01 00:00:00+09:00',
                        TIMESTAMP WITH TIME ZONE '2026-06-02 00:00:00+09:00', 'Holiday', current_timestamp)
                """, id, resourceId);
    }

    @Test
    void updatesAvailabilityRuleHoursAndPolicy() throws Exception {
        insertRule(100, 1);
        String body = """
                {
                  "dayOfWeek": 1,
                  "startTime": "10:00",
                  "endTime": "20:00",
                  "isOpen": false,
                  "leadTimeMinutes": 120,
                  "sameDayCutoffTime": "08:00"
                }
                """;
        mockMvc.perform(put(RULES + "/100").requestAttr("userId", 1L)
                        .contentType("application/json").content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.startTime").value("10:00:00"))
                .andExpect(jsonPath("$.data.endTime").value("20:00:00"))
                .andExpect(jsonPath("$.data.isOpen").value(false))
                .andExpect(jsonPath("$.data.leadTimeMinutes").value(120));

        Integer lead = jdbcTemplate.queryForObject(
                "select lead_time_minutes from availability_rules where id = 100", Integer.class);
        assertThat(lead).isEqualTo(120);
    }

    @Test
    void updateRejectsInvalidRuleBody() throws Exception {
        insertRule(100, 1);
        mockMvc.perform(put(RULES + "/100").requestAttr("userId", 1L).contentType("application/json")
                        .content("{ \"dayOfWeek\": 8, \"startTime\": \"10:00\", \"endTime\": \"20:00\", "
                                + "\"isOpen\": true, \"leadTimeMinutes\": -1 }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void updateReturnsNotFoundForRuleOfAnotherResource() throws Exception {
        insertSecondResource();
        insertRule(200, 2);
        String body = """
                { "dayOfWeek": 1, "startTime": "10:00", "endTime": "20:00", "isOpen": true, "leadTimeMinutes": 0 }
                """;
        mockMvc.perform(put(RULES + "/200").requestAttr("userId", 1L)
                        .contentType("application/json").content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RULE_NOT_FOUND"));

        String start = jdbcTemplate.queryForObject(
                "select cast(start_time as varchar) from availability_rules where id = 200", String.class);
        assertThat(start).startsWith("09:00");
    }

    @Test
    void deletesAvailabilityRule() throws Exception {
        insertRule(100, 1);
        mockMvc.perform(delete(RULES + "/100").requestAttr("userId", 1L))
                .andExpect(status().isOk());

        Integer count = jdbcTemplate.queryForObject("select count(*) from availability_rules", Integer.class);
        assertThat(count).isZero();
    }

    @Test
    void deleteRuleReturnsNotFoundForUnknownOrForeignRule() throws Exception {
        insertSecondResource();
        insertRule(200, 2);
        mockMvc.perform(delete(RULES + "/999999").requestAttr("userId", 1L))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(RULES + "/200").requestAttr("userId", 1L))
                .andExpect(status().isNotFound());

        Integer count = jdbcTemplate.queryForObject("select count(*) from availability_rules", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void listsOnlyThisResourcesBlackoutPeriods() throws Exception {
        insertSecondResource();
        insertBlackout(100, 1);
        insertBlackout(200, 2);
        mockMvc.perform(get(BLACKOUTS).requestAttr("userId", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].reason").value("Holiday"));
    }

    @Test
    void deletesBlackoutPeriod() throws Exception {
        insertBlackout(100, 1);
        mockMvc.perform(delete(BLACKOUTS + "/100").requestAttr("userId", 1L))
                .andExpect(status().isOk());

        Integer count = jdbcTemplate.queryForObject("select count(*) from blackout_periods", Integer.class);
        assertThat(count).isZero();
    }

    @Test
    void deleteBlackoutReturnsNotFoundForForeignPeriod() throws Exception {
        insertSecondResource();
        insertBlackout(200, 2);
        mockMvc.perform(delete(BLACKOUTS + "/200").requestAttr("userId", 1L))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("BLACKOUT_NOT_FOUND"));

        Integer count = jdbcTemplate.queryForObject("select count(*) from blackout_periods", Integer.class);
        assertThat(count).isEqualTo(1);
    }

    @Test
    void createBlackoutRejectsMissingDates() throws Exception {
        mockMvc.perform(post(BLACKOUTS).requestAttr("userId", 1L).contentType("application/json")
                        .content("{ \"reason\": \"No dates\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
