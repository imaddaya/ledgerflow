package com.ledgerflow;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="recurring_transfers")
public class RecurringTransfer {
    @Id UUID id=UUID.randomUUID();
    @ManyToOne(optional=false) @JoinColumn(name="from_account_id") Account fromAccount;
    @ManyToOne(optional=false) @JoinColumn(name="to_account_id") Account toAccount;
    @ManyToOne(optional=false) @JoinColumn(name="created_by") AppUser createdBy;
    @Column(nullable=false) long amountMinor;
    @Column(nullable=false) String description;
    @Column(nullable=false) int intervalDays;
    @Column(nullable=false) Instant nextRunAt;
    @Column(nullable=false) String status="ACTIVE";
    @Column(nullable=false) Instant createdAt=Instant.now();
    UUID lastTransferId;
    @Version long version;
    protected RecurringTransfer() {}
}
