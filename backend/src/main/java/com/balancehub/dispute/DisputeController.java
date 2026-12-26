package com.balancehub.dispute;

import com.balancehub.auth.Problems.Failure;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1")
class DisputeController {
    private final DisputeService service;
    DisputeController(DisputeService service) { this.service=service; }

    private UUID key(String input) {
        try {
            if (input!=null && UUID.fromString(input).toString().equalsIgnoreCase(input))
                return UUID.fromString(input);
        } catch (IllegalArgumentException ignored) {}
        throw new Failure(400,"VALIDATION_ERROR");
    }

    @GetMapping("/shares/{share}/{kind:disputes|corrections}")
    Object history(@AuthenticationPrincipal UUID actor,@PathVariable UUID share,@PathVariable String kind) {
        return service.history(actor,share,kind);
    }

    @PostMapping("/shares/{share}/{kind:disputes|corrections}")
    @ResponseStatus(HttpStatus.CREATED)
    JsonNode open(@AuthenticationPrincipal UUID actor,@PathVariable UUID share,@PathVariable String kind,
                  @RequestHeader(name="Idempotency-Key",required=false) String key,@RequestBody JsonNode body) {
        if (body.size()!=1 || !body.has("reason") || !body.get("reason").isString())
            throw new Failure(400,"VALIDATION_ERROR");
        String reason=body.get("reason").asString().strip();
        if (reason.isBlank() || reason.length()>300 || reason.codePoints().anyMatch(Character::isISOControl))
            throw new Failure(400,"VALIDATION_ERROR");
        return service.open(actor,key(key),share,kind,reason);
    }

    @PostMapping({"/{kind:disputes}/{id}/{action:request-dismissal|accept-dismissal|reject-dismissal}",
                  "/{kind:corrections}/{id}/{action:approve|reject|cancel}"})
    JsonNode decide(@AuthenticationPrincipal UUID actor,@PathVariable UUID id,@PathVariable String kind,
                    @PathVariable String action,@RequestHeader(name="Idempotency-Key",required=false) String key,
                    @RequestBody(required=false) JsonNode body) {
        if (body!=null && (!body.isObject() || !body.isEmpty())) throw new Failure(400,"VALIDATION_ERROR");
        return service.decide(actor,key(key),id,kind,action);
    }
}
