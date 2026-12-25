package com.ledgerflow;

import static com.ledgerflow.ApiModels.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecurringService {
    private final RecurringRepository schedules;
    private final TransferService transfers;
    private final AccountRepository accounts;
    private final UserRepository users;
    RecurringService(RecurringRepository schedules,TransferService transfers,AccountRepository accounts,UserRepository users) {
        this.schedules=schedules;this.transfers=transfers;this.accounts=accounts;this.users=users;
    }
    private RecurringView view(RecurringTransfer r) {
        return new RecurringView(r.id,r.fromAccount.id,r.fromAccount.name,r.toAccount.id,r.toAccount.name,
            r.amountMinor,r.description,r.intervalDays,r.nextRunAt,r.status,r.createdBy.email,
            "A different admin must approve every generated transfer",r.lastTransferId);
    }
    @Transactional(readOnly=true)
    public List<RecurringView> list() {return schedules.findAllByOrderByCreatedAtDesc().stream().map(this::view).toList();}
    @Transactional
    public RecurringView create(CreateRecurring body,String email) {
        if(body.fromAccountId().equals(body.toAccountId())) throw new DomainException(400,"Choose two different merchant accounts");
        AppUser maker=transfers.actor(email);
        users.lockById(maker.id).orElseThrow();
        long amount=Money.minor(body.amount());
        Instant first=body.firstRunAt().truncatedTo(ChronoUnit.MICROS);
        var previous=schedules.findByCreatedByIdAndIdempotencyKey(maker.id,body.idempotencyKey());
        if(previous.isPresent()) {
            var prior=previous.get();
            if(!prior.fromAccount.id.equals(body.fromAccountId())||!prior.toAccount.id.equals(body.toAccountId())||
                prior.amountMinor!=amount||!prior.description.equals(body.description().trim())||
                prior.intervalDays!=body.intervalDays()||!prior.firstRunAt.equals(first))
                throw DomainException.conflict("This idempotency key already belongs to a different schedule request");
            return view(prior);
        }
        if(first.isBefore(Instant.now())) throw new DomainException(400,"Choose a future first run time");
        RecurringTransfer r=new RecurringTransfer();
        r.fromAccount=merchant(body.fromAccountId());r.toAccount=merchant(body.toAccountId());
        r.createdBy=maker;r.amountMinor=amount;
        r.description=body.description().trim();r.intervalDays=body.intervalDays();r.nextRunAt=first;r.firstRunAt=first;r.idempotencyKey=body.idempotencyKey();
        schedules.save(r);transfers.audit(email,"RECURRING_CREATED",r.id,"Simulated; each occurrence requires approval");
        return view(r);
    }
    private Account merchant(UUID id) {
        Account a=accounts.findById(id).orElseThrow(()->DomainException.missing("Account not found"));
        if(a.type!=AccountType.MERCHANT) throw new DomainException(400,"Only merchant accounts may be scheduled");
        return a;
    }
    @Transactional
    public RecurringView control(UUID id,String action,String email) {
        RecurringTransfer r=schedules.lockById(id).orElseThrow(()->DomainException.missing("Schedule not found"));
        AppUser actor=transfers.actor(email);
        if(!actor.id.equals(r.createdBy.id)&&actor.role!=Role.ADMIN) throw new DomainException(403,"Only the maker or an admin can manage this schedule");
        if(r.status.equals("CANCELLED")) throw DomainException.conflict("Cancelled schedules cannot change");
        if((action.equals("pause")&&r.status.equals("PAUSED"))||(action.equals("resume")&&r.status.equals("ACTIVE"))) return view(r);
        r.status=switch(action) {case "pause"->"PAUSED";case "resume"->"ACTIVE";case "cancel"->"CANCELLED";default->throw new DomainException(400,"Use pause, resume or cancel");};
        // Resume starts a fresh interval; paused occurrences are intentionally skipped.
        if(action.equals("resume")) r.nextRunAt=Instant.now().plus(r.intervalDays,ChronoUnit.DAYS);
        transfers.audit(email,"RECURRING_"+action.toUpperCase(),r.id,"Existing pending transfers keep their approval policy");
        return view(r);
    }
    @Transactional(readOnly=true)
    public List<UUID> due() {return schedules.due(Instant.now(),PageRequest.of(0,25));}
    @Transactional
    public void run(UUID id) {
        RecurringTransfer r=schedules.lockById(id).orElseThrow();
        if(!r.status.equals("ACTIVE")||r.nextRunAt.isAfter(Instant.now())) return;
        String key="rec-"+r.id+"-"+r.nextRunAt.getEpochSecond();
        CreatedTransfer created=transfers.create(new CreateTransfer(r.fromAccount.id,r.toAccount.id,
            java.math.BigDecimal.valueOf(r.amountMinor,2),r.description,key),r.createdBy.email);
        r.lastTransferId=created.transfer().id();r.nextRunAt=r.nextRunAt.plus(r.intervalDays,ChronoUnit.DAYS);
        transfers.audit(r.createdBy.email,"RECURRING_GENERATED",r.id,created.transfer().reference()+" pending separate approval");
    }
}
