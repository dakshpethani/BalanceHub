package com.balancehub.expense;

import java.util.UUID;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/expenses")
class ExpenseController {
    private final ExpenseService service;
    ExpenseController(ExpenseService service) { this.service=service; }

    @PostMapping("/{id}/shares/{shareId}/{action:approve|reject|cancel}")
    JsonNode decide(@AuthenticationPrincipal UUID actor, @PathVariable UUID id, @PathVariable UUID shareId,
                    @PathVariable String action, @RequestHeader(name="Idempotency-Key",required=false) String key,
                    @RequestBody(required=false) JsonNode body) {
        return service.decide(actor,id,shareId,action,ExpenseCommand.uuid(key),body);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    JsonNode create(@AuthenticationPrincipal UUID actor,
                    @RequestHeader(name="Idempotency-Key",required=false) String key,
                    @RequestBody JsonNode body) {
        return service.create(actor,ExpenseCommand.uuid(key),body);
    }

    @GetMapping("/{id}")
    ExpenseService.Expense detail(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return service.detail(actor,id);
    }

    @GetMapping
    ExpenseService.Page list(@AuthenticationPrincipal UUID actor,
            @RequestParam(required=false) String role, @RequestParam(required=false) String category,
            @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
            @RequestParam(defaultValue="20") int limit, @RequestParam(required=false) String cursor) {
        return service.list(actor,role,category,from,to,limit,cursor);
    }
}
