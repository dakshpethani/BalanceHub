package com.balancehub.settlement;

import java.util.UUID;
import com.balancehub.wallet.WalletChoice;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/settlements")
class SettlementController {
    private final SettlementService service;
    SettlementController(SettlementService service) { this.service=service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    JsonNode create(@AuthenticationPrincipal UUID actor,
                    @RequestHeader(name="Idempotency-Key",required=false) String key,
                    @RequestBody JsonNode body) {
        var choice=WalletChoice.parse(body);
        return service.create(actor,SettlementCommand.uuid(key),SettlementCommand.parse(choice.body()),SettlementCommand.reference(choice.body()),
                !body.has("useWallet") || choice.enabled());
    }

    @PostMapping("/{id}/{action:confirm|reject|dispute|cancel}")
    JsonNode decide(@AuthenticationPrincipal UUID actor, @PathVariable UUID id, @PathVariable String action,
                    @RequestHeader(name="Idempotency-Key",required=false) String key,
                    @RequestBody(required=false) JsonNode body) {
        var choice=WalletChoice.parse(body);
        if (choice.enabled() && !"confirm".equals(action)) throw new com.balancehub.auth.Problems.Failure(400,"VALIDATION_ERROR");
        return service.decide(actor,id,action,SettlementCommand.uuid(key),SettlementCommand.reason(action,choice.body()),
                action.equals("confirm") && (body==null || !body.has("useWallet") || choice.enabled()));
    }

    @GetMapping("/{id}")
    SettlementService.Payment detail(@AuthenticationPrincipal UUID actor,@PathVariable UUID id) {
        return service.detail(actor,id);
    }

    @GetMapping
    SettlementService.Page list(@AuthenticationPrincipal UUID actor,
            @RequestParam(required=false) UUID connectionId,@RequestParam(required=false) String status,
            @RequestParam(defaultValue="false") boolean incomingOnly,
            @RequestParam(defaultValue="20") int limit,@RequestParam(required=false) String cursor) {
        return service.list(actor,connectionId,status,limit,cursor,incomingOnly);
    }
}
