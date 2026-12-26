package com.balancehub.ledger;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
class LedgerController {
    private final LedgerQueries queries;

    LedgerController(LedgerQueries queries) { this.queries=queries; }

    @GetMapping("/dashboard")
    LedgerQueries.Dashboard dashboard(@AuthenticationPrincipal UUID actor) {
        return queries.dashboard(actor);
    }

    @GetMapping("/connections/{id}/balance")
    LedgerQueries.Balance balance(@AuthenticationPrincipal UUID actor,@PathVariable UUID id) {
        return queries.balance(actor,id);
    }

    @GetMapping({"/activity","/connections/{id}/activity"})
    LedgerQueries.Page activity(@AuthenticationPrincipal UUID actor,@PathVariable(required=false) UUID id,
            @RequestParam(required=false) String type,@RequestParam(defaultValue="20") int limit,
            @RequestParam(required=false) String cursor) {
        return queries.activity(actor,id,type,limit,cursor);
    }
}
