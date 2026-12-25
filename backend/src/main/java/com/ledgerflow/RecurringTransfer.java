package com.ledgerflow;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="recurring_transfers", uniqueConstraints=@UniqueConstraint(name="unique_recurring_actor_request", columnNames={"created_by","idempotency_key"}))
public class RecurringTransfer {
    @Id UUID id=UUID.randomUUID();
    @ManyToOne(optional=false) @JoinColumn(name="from_account_id") Account fromAccount;
    @ManyToOne(optional=false) @JoinColumn(name="to_account_id") Account toAccount;
    @ManyToOne(optional=false) @JoinColumn(name="created_by") AppUser createdBy;
    @Column(nullable=false) long amountMinor;
    @Column(nullable=false) String description;
    @Column(nullable=false) int intervalDays;
    @Column(nullable=false) Instant nextRunAt;
    @Column(nullable=false) Instant firstRunAt;
    @Column(nullable=false, length=80) String idempotencyKey;
    @Column(nullable=false) String status="ACTIVE";
    @Column(nullable=false) Instant createdAt=Instant.now();
    UUID lastTransferId;
    @Version long version;
    protected RecurringTransfer() {}
}
