package com.ledgerflow;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

/** Run with ./mvnw -Ppostgres-tests verify when Docker is running. */
@SpringBootTest @ActiveProfiles("postgres") @Testcontainers
class PostgresIT {
    @Container static PostgreSQLContainer postgres=new PostgreSQLContainer("postgres:17-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",postgres::getJdbcUrl);r.add("spring.datasource.username",postgres::getUsername);r.add("spring.datasource.password",postgres::getPassword);
    }
    @Autowired TransferService transfers;@Autowired AccountRepository accounts;@Autowired LedgerService ledger;
    @Autowired RecurringService recurring;@Autowired RecurringRepository schedules;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Test void migrationRetainsExistingLedgerAndBackfillsOldSchedules() {
        String schema="migration_retention";
        org.flywaydb.core.Flyway.configure().dataSource(postgres.getJdbcUrl(),postgres.getUsername(),postgres.getPassword())
            .schemas(schema).defaultSchema(schema).target("2").load().migrate();
        var tables=java.util.List.of("app_users","accounts","transfers","journal_entries","journal_lines","audit_events","statement_imports","statement_rows");
        var snapshots=new java.util.LinkedHashMap<String,java.util.List<java.util.Map<String,Object>>>();
        for(String table:tables) {
            jdbc.execute("INSERT INTO "+schema+"."+table+" SELECT * FROM public."+table);
            snapshots.put(table,jdbc.queryForList("SELECT * FROM "+schema+"."+table+" ORDER BY id"));
        }
        var from=accounts.findByCode("CEDAR").orElseThrow();var to=accounts.findByCode("NILE").orElseThrow();
        UUID schedule=UUID.randomUUID();
        jdbc.update("INSERT INTO "+schema+".recurring_transfers(id,from_account_id,to_account_id,created_by,amount_minor,description,interval_days,next_run_at,status,created_at) VALUES (?,?,?,(SELECT id FROM public.app_users WHERE email=?),125,'Legacy schedule',7,CURRENT_TIMESTAMP,'PAUSED',CURRENT_TIMESTAMP)",schedule,from.id,to.id,"operator@ledgerflow.demo");
        var oldRow=jdbc.queryForMap("SELECT * FROM "+schema+".recurring_transfers WHERE id=?",schedule);
        var latest=org.flywaydb.core.Flyway.configure().dataSource(postgres.getJdbcUrl(),postgres.getUsername(),postgres.getPassword())
            .schemas(schema).defaultSchema(schema).load();
        latest.migrate();latest.validate();
        assertThat(latest.migrate().migrationsExecuted).isZero();
        for(String table:tables) assertThat(jdbc.queryForList("SELECT * FROM "+schema+"."+table+" ORDER BY id")).isEqualTo(snapshots.get(table));
        var newRow=jdbc.queryForMap("SELECT * FROM "+schema+".recurring_transfers WHERE id=?",schedule);
        for(var entry:oldRow.entrySet()) assertThat(newRow.get(entry.getKey())).isEqualTo(entry.getValue());
        assertThat(newRow.get("idempotency_key")).isEqualTo(schedule.toString());
        assertThat(newRow.get("first_run_at")).isEqualTo(oldRow.get("next_run_at"));
    }
    @Test void concurrentRecurringCreationReplaysOneIdentityOnPostgres() throws Exception {
        var from=accounts.findByCode("CEDAR").orElseThrow();var to=accounts.findByCode("NILE").orElseThrow();
        var body=new ApiModels.CreateRecurring(from.id,to.id,new BigDecimal("1.25"),"Postgres schedule retry",7,
            java.time.Instant.now().plusSeconds(60),UUID.randomUUID().toString());
        long before=schedules.count();
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first=pool.submit(()->recurring.create(body,"operator@ledgerflow.demo"));
            var retry=pool.submit(()->recurring.create(body,"operator@ledgerflow.demo"));
            var identity=first.get(10,java.util.concurrent.TimeUnit.SECONDS).id();
            assertThat(retry.get(10,java.util.concurrent.TimeUnit.SECONDS).id()).isEqualTo(identity);
            assertThat(recurring.create(body,"operator@ledgerflow.demo").id()).isEqualTo(identity);
        }
        assertThat(schedules.count()).isEqualTo(before+1);
        var changed=new ApiModels.CreateRecurring(from.id,to.id,new BigDecimal("2.00"),body.description(),7,
            body.firstRunAt(),body.idempotencyKey());
        assertThatThrownBy(()->recurring.create(changed,"operator@ledgerflow.demo")).hasMessageContaining("different schedule request");
    }
    @Test void recurringOccurrenceIsExactlyOnceAndPendingOnPostgres() throws Exception {
        var from=accounts.findByCode("CEDAR").orElseThrow();var to=accounts.findByCode("NILE").orElseThrow();
        var schedule=recurring.create(new ApiModels.CreateRecurring(from.id,to.id,new BigDecimal("2.50"),"Postgres recurring test",7,java.time.Instant.now().plusSeconds(60),UUID.randomUUID().toString()),"operator@ledgerflow.demo");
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
