package com.balancehub.connection;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Locale;
import java.util.UUID;
import com.balancehub.connection.ConnectionService.*;

@RestController
@RequestMapping("/api/v1/connections")
class ConnectionController {
    private final ConnectionService service;

    ConnectionController(ConnectionService service) { this.service = service; }

    record Request(@NotBlank @Email @Size(max=254) String email) {
        Request { email = email==null ? null : email.strip().toLowerCase(Locale.ROOT); }
    }

    @PostMapping("/requests")
    ResponseEntity<Pair> invite(@AuthenticationPrincipal UUID actor, @Valid @RequestBody Request request) {
        var result = service.invite(actor,request.email());
        return ResponseEntity.status(result.created() ? 201 : 200).body(result.pair());
    }

    @GetMapping
    Page list(@AuthenticationPrincipal UUID actor, @RequestParam(required=false) Status status,
              @RequestParam(defaultValue="20") int limit, @RequestParam(required=false) String cursor) {
        return service.list(actor,status,limit,cursor);
    }

    @GetMapping("/{id}")
    Pair detail(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return service.detail(actor,id);
    }

    @PostMapping("/{id}/accept")
    Pair accept(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return service.decide(actor,id,Status.ACCEPTED);
    }

    @PostMapping("/{id}/reject")
    Pair reject(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return service.decide(actor,id,Status.REJECTED);
    }

    @PostMapping("/{id}/cancel")
    Pair cancel(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return service.decide(actor,id,Status.CANCELLED);
    }

    @PostMapping("/{id}/remove")
    Pair remove(@AuthenticationPrincipal UUID actor, @PathVariable UUID id) {
        return service.decide(actor,id,Status.REMOVED);
    }
}
