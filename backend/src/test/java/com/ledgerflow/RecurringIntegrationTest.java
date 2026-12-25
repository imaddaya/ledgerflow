package com.ledgerflow;

import static org.assertj.core.api.Assertions.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest @ActiveProfiles("test") @org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
class RecurringIntegrationTest {
    @Autowired RecurringService service;@Autowired RecurringRepository schedules;
    @Autowired TransferService transfers;@Autowired TransferRepository transferRows;
    @Autowired AccountRepository accounts;@Autowired LedgerService ledger;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Test void recurringApiEnforcesAuthenticationCsrfRolesAndInputBounds() throws Exception {
        var post=org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/recurring");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/recurring"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        String body="""
            {"fromAccountId":"%s","toAccountId":"%s","amount":"1.00","description":"API boundary",
             "intervalDays":0,"firstRunAt":"2020-01-01T12:00:00Z","idempotencyKey":"api-boundary-key"}
            """.formatted(accounts.findByCode("CEDAR").orElseThrow().id,accounts.findByCode("NILE").orElseThrow().id);
        mvc.perform(post.with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("operator@ledgerflow.demo").roles("OPERATOR"))
            .contentType("application/json").content(body))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/recurring")
            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("viewer@ledgerflow.demo").roles("VIEWER"))
            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).contentType("application/json").content(body.replace("\"intervalDays\":0","\"intervalDays\":7")))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/recurring")
            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("operator@ledgerflow.demo").roles("OPERATOR"))
            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).contentType("application/json").content(body))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
    }
    UUID create(){return service.create(new ApiModels.CreateRecurring(accounts.findByCode("CEDAR").orElseThrow().id,
        accounts.findByCode("NILE").orElseThrow().id,new BigDecimal("1.25"),"Recurring synthetic test",7,Instant.now().plusSeconds(60),UUID.randomUUID().toString()),"operator@ledgerflow.demo").id();}
    void makeDue(UUID id){new TransactionTemplate(transactions).executeWithoutResult(s->{var row=schedules.findById(id).orElseThrow();row.nextRunAt=Instant.now().minusSeconds(30);});}
    @Test void concurrentTicksGenerateOnePendingTransferAndNeverPostAutomatically() throws Exception {
        UUID id=create();makeDue(id);long count=transferRows.count();
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->service.run(id));var b=pool.submit(()->service.run(id));a.get(10,TimeUnit.SECONDS);b.get(10,TimeUnit.SECONDS);
        }
        assertThat(transferRows.count()).isEqualTo(count+1);
        var row=schedules.findById(id).orElseThrow();var detail=transfers.detail(row.lastTransferId);
        assertThat(detail.transfer().status()).isEqualTo("PENDING");assertThat(detail.journal()).isEmpty();
        assertThatThrownBy(()->transfers.approve(row.lastTransferId,"operator@ledgerflow.demo")).hasMessageContaining("different user");
        transfers.approve(row.lastTransferId,"approver@ledgerflow.demo");
        assertThat(ledger.integrity().balanced()).isTrue();assertThat(ledger.integrity().accountBalancesMatch()).isTrue();
        service.run(id);assertThat(transferRows.count()).isEqualTo(count+1);
    }
    @Test void pausedCancelledAndForeignMakerRules() {
        UUID id=create();makeDue(id);long count=transferRows.count();
        service.control(id,"pause","operator@ledgerflow.demo");service.run(id);assertThat(transferRows.count()).isEqualTo(count);
        assertThatThrownBy(()->service.control(id,"resume","viewer@ledgerflow.demo")).hasMessageContaining("maker or an admin");
        var resumed=service.control(id,"resume","operator@ledgerflow.demo");assertThat(resumed.nextRunAt()).isAfter(Instant.now());
        makeDue(id);service.control(id,"cancel","approver@ledgerflow.demo");service.run(id);
        assertThat(transferRows.count()).isEqualTo(count);
        assertThatThrownBy(()->service.control(id,"resume","operator@ledgerflow.demo")).hasMessageContaining("Cancelled");
    }
    @Test void concurrentCreateReplaysOneScheduleAndRejectsChangedPayload() throws Exception {
        UUID from=accounts.findByCode("CEDAR").orElseThrow().id,to=accounts.findByCode("NILE").orElseThrow().id;
        String key=UUID.randomUUID().toString();Instant first=Instant.now().plusSeconds(120);
        var body=new ApiModels.CreateRecurring(from,to,new BigDecimal("1.25"),"Retry schedule",7,first,key);
        long before=schedules.count();UUID identity;
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->service.create(body,"operator@ledgerflow.demo"));
            var b=pool.submit(()->service.create(body,"operator@ledgerflow.demo"));
            identity=a.get(10,TimeUnit.SECONDS).id();assertThat(b.get(10,TimeUnit.SECONDS).id()).isEqualTo(identity);
        }
        assertThat(schedules.count()).isEqualTo(before+1);
        makeDue(identity);service.run(identity);
        assertThat(service.create(body,"operator@ledgerflow.demo").id()).isEqualTo(identity);
        var changed=new ApiModels.CreateRecurring(from,to,new BigDecimal("2.00"),"Retry schedule",7,first,key);
        assertThatThrownBy(()->service.create(changed,"operator@ledgerflow.demo")).hasMessageContaining("different schedule request");
        assertThat(schedules.count()).isEqualTo(before+1);
    }

}
