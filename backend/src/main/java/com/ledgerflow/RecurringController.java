package com.ledgerflow;

import static com.ledgerflow.ApiModels.*;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/recurring")
public class RecurringController {
    private final RecurringService service;
    RecurringController(RecurringService service){this.service=service;}
    @GetMapping List<RecurringView> list(){return service.list();}
    @PostMapping @ResponseStatus(org.springframework.http.HttpStatus.CREATED) @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    RecurringView create(@Valid @RequestBody CreateRecurring body,Principal actor){return service.create(body,actor.getName());}
    @PostMapping("/{id}/{action}") @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    RecurringView control(@PathVariable UUID id,@PathVariable String action,Principal actor){return service.control(id,action,actor.getName());}
}
