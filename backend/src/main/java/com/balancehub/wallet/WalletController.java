package com.balancehub.wallet;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wallet")
class WalletController {
    private final WalletService wallets;
    WalletController(WalletService wallets) { this.wallets=wallets; }

    @GetMapping
    WalletService.Summary summary(@AuthenticationPrincipal UUID actor) {
        return wallets.summary(actor);
    }

    @GetMapping("/transactions")
    WalletService.Page history(@AuthenticationPrincipal UUID actor,
            @RequestParam(defaultValue="20") int limit,@RequestParam(required=false) String cursor,
            @RequestParam(required=false) UUID settlementId) {
        return wallets.history(actor,limit,cursor,settlementId);
    }

    @PostMapping("/transactions")
    @ResponseStatus(HttpStatus.CREATED)
    JsonNode record(@AuthenticationPrincipal UUID actor,
                    @RequestHeader(name="Idempotency-Key",required=false) String key,
                    @RequestBody JsonNode body) {
        return wallets.record(actor,WalletService.uuid(key),body);
    }
}
