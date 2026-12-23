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

@SpringBootTest @ActiveProfiles("test")
class RecurringIntegrationTest {
    @Autowired RecurringService service;@Autowired RecurringRepository schedules;
    @Autowired TransferService transfers;@Autowired TransferRepository transferRows;
    @Autowired AccountRepository accounts;@Autowired LedgerService ledger;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    UUID create(){return service.create(new ApiModels.CreateRecurring(accounts.findByCode("CEDAR").orElseThrow().id,
        accounts.findByCode("NILE").orElseThrow().id,new BigDecimal("1.25"),"Recurring synthetic test",7,Instant.now().plusSeconds(60)),"operator@ledgerflow.demo").id();}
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
}
