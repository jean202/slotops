package com.jean325.slotops.reservation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jean325.slotops.support.FixedClockConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Many customers request the same slot at the same moment. The overlap check and the insert
 * must not interleave across transactions, or the slot is double-booked.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FixedClockConfig.class)
@Sql("/sql/clean.sql")
class ConcurrentReservationTest {

    private static final int REQUESTS = 8;

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("""
                insert into organizations (id, name, slug, status, created_at, updated_at)
                values (1, 'Demo Org', 'demo-org', 'ACTIVE', current_timestamp, current_timestamp)
                """);
        jdbcTemplate.execute("""
                insert into locations (id, organization_id, name, timezone, status, created_at, updated_at)
                values (1, 1, 'Gangnam Studio', 'Asia/Seoul', 'ACTIVE', current_timestamp, current_timestamp)
                """);
        jdbcTemplate.execute("""
                insert into resources (
                    id, organization_id, location_id, resource_type, name, capacity,
                    slot_unit_minutes, min_booking_minutes, max_booking_minutes, buffer_minutes,
                    base_price, currency, status, created_at, updated_at
                ) values (
                    12, 1, 1, 'ROOM', 'Focus Room A', 4, 60, 60, 180, 0,
                    18000.00, 'KRW', 'ACTIVE', current_timestamp, current_timestamp
                )
                """);
        jdbcTemplate.execute("""
                insert into availability_rules (
                    resource_id, day_of_week, start_time, end_time, is_open, lead_time_minutes,
                    created_at, updated_at
                ) values (12, 1, '09:00', '18:00', true, 0, current_timestamp, current_timestamp)
                """);
    }

    private int book(int customerNo) throws Exception {
        String body = """
                {
                  "resourceId": 12, "date": "2026-06-15", "startTime": "10:00", "durationMinutes": 60,
                  "guestCount": 2,
                  "customer": { "name": "Customer %d", "email": null, "phone": "010-0000-%04d" }
                }
                """.formatted(customerNo, customerNo);
        return mockMvc.perform(post("/api/v1/public/reservations").contentType("application/json").content(body))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void sameSlotRequestedConcurrentlyIsBookedExactlyOnce() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(REQUESTS);
        List<Future<Integer>> results = new ArrayList<>();
        try {
            for (int i = 0; i < REQUESTS; i++) {
                int customerNo = i;
                Callable<Integer> request = () -> {
                    start.await();
                    return book(customerNo);
                };
                results.add(pool.submit(request));
            }
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get(30, TimeUnit.SECONDS));
            }

            assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
            assertThat(statuses).filteredOn(s -> s != 201).containsOnly(409);
        } finally {
            pool.shutdownNow();
        }

        Integer booked = jdbcTemplate.queryForObject(
                "select count(*) from reservations where resource_id = 12", Integer.class);
        assertThat(booked).isEqualTo(1);
    }
}
