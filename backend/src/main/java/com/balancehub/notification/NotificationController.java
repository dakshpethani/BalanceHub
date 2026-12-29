package com.balancehub.notification;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {
    private final NotificationService service;
    NotificationController(NotificationService service) { this.service=service; }

    @GetMapping
    NotificationService.Page list(@AuthenticationPrincipal UUID actor,
            @RequestParam(defaultValue="false") boolean unreadOnly,
            @RequestParam(defaultValue="20") int limit,@RequestParam(required=false) String cursor) {
        return service.list(actor,unreadOnly,limit,cursor);
    }

    @GetMapping("/email-preferences")
    NotificationService.Preference preference(@AuthenticationPrincipal UUID actor) {
        return service.preference(actor);
    }

    @PatchMapping("/email-preferences")
    NotificationService.Preference preference(@AuthenticationPrincipal UUID actor,
            @RequestBody tools.jackson.databind.JsonNode body) {
        if (!body.isObject() || body.size()!=1 || !body.path("enabled").isBoolean())
            throw new com.balancehub.auth.Problems.Failure(400,"VALIDATION_ERROR");
        return service.preference(actor,body.get("enabled").asBoolean());
    }

    @GetMapping("/unread-count")
    NotificationService.Snapshot snapshot(@AuthenticationPrincipal UUID actor) {
        return service.snapshot(actor);
    }

    @PatchMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@AuthenticationPrincipal UUID actor,@PathVariable UUID id) {
        service.read(actor,id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll(@AuthenticationPrincipal UUID actor) {
        service.read(actor,null);
    }
}
