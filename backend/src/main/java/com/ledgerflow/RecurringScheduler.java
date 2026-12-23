package com.ledgerflow;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component @ConditionalOnProperty(name="app.recurring-enabled",havingValue="true",matchIfMissing=true)
public class RecurringScheduler {
    private static final Logger log=LoggerFactory.getLogger(RecurringScheduler.class);
    private final RecurringService service;
    RecurringScheduler(RecurringService service){this.service=service;}
    @Scheduled(fixedDelayString="${app.recurring-delay-ms:30000}")
    public void tick(){for(var id:service.due()) try{service.run(id);}catch(RuntimeException error){log.warn("Recurring schedule {} failed; transaction rolled back",id,error);}}
}
