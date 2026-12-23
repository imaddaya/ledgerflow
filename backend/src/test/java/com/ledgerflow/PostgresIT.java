package com.ledgerflow;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

/** Run with ./mvnw -Ppostgres-tests verify when Docker is running. */
@SpringBootTest @ActiveProfiles("postgres") @Testcontainers
class PostgresIT {
    @Container static PostgreSQLContainer<?> postgres=new PostgreSQLContainer<>("postgres:17-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",postgres::getJdbcUrl);r.add("spring.datasource.username",postgres::getUsername);r.add("spring.datasource.password",postgres::getPassword);
    }
    @Autowired TransferService transfers;@Autowired AccountRepository accounts;@Autowired LedgerService ledger;
    @Autowired RecurringService recurring;@Autowired RecurringRepository schedules;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Test void recurringOccurrenceIsExactlyOnceAndPendingOnPostgres() throws Exception {
        var from=accounts.findByCode("CEDAR").orElseThrow();var to=accounts.findByCode("NILE").orElseThrow();
        var schedule=recurring.create(new ApiModels.CreateRecurring(from.id,to.id,new BigDecimal("2.50"),"Postgres recurring test",7,java.time.Instant.now().plusSeconds(60)),"operator@ledgerflow.demo");
        jdbc.update("UPDATE recurring_transfers SET next_run_at=CURRENT_TIMESTAMP-INTERVAL '1 minute' WHERE id=?",schedule.id());
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->recurring.run(schedule.id()));var b=pool.submit(()->recurring.run(schedule.id()));a.get();b.get();
        }
        var result=schedules.findById(schedule.id()).orElseThrow();
        assertThat(transfers.detail(result.lastTransferId).transfer().status()).isEqualTo("PENDING");
        assertThat(transfers.detail(result.lastTransferId).journal()).isEmpty();
        recurring.run(schedule.id());
        assertThat(schedules.findById(schedule.id()).orElseThrow().lastTransferId).isEqualTo(result.lastTransferId);
        transfers.approve(result.lastTransferId,"approver@ledgerflow.demo");
        assertThat(ledger.integrity().balanced()).isTrue();assertThat(ledger.integrity().accountBalancesMatch()).isTrue();
    }
    @Test void flywaySchemaAndDoubleEntryWorkOnPostgres() {
        var from=accounts.findByCode("CEDAR").orElseThrow();var to=accounts.findByCode("NILE").orElseThrow();
        var result=transfers.create(new ApiModels.CreateTransfer(from.id,to.id,new BigDecimal("5.25"),"Postgres integration",UUID.randomUUID().toString()),"operator@ledgerflow.demo");
        transfers.approve(result.transfer().id(),"approver@ledgerflow.demo");
        assertThat(ledger.integrity().balanced()).isTrue();assertThat(ledger.integrity().accountBalancesMatch()).isTrue();
        assertThat(transfers.detail(result.transfer().id()).journal()).hasSize(1);
    }
}
