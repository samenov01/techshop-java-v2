package kz.techshop.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import kz.techshop.domain.ReturnStatus;
import kz.techshop.domain.TicketTopic;
import kz.techshop.security.AuthUser;
import kz.techshop.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** After-sales for customers: support chat, returns and received compensations. */
@RestController
@RequestMapping("/api")
public class SupportController {
    private final SupportService support;
    private final ReturnService returns;
    private final CompensationService compensations;

    public SupportController(SupportService support, ReturnService returns, CompensationService compensations) {
        this.support = support;
        this.returns = returns;
        this.compensations = compensations;
    }

    public record TicketRequest(@NotBlank @Size(max = 2000) String message, Long orderId, TicketTopic topic) {
    }

    public record MessageRequest(@NotBlank @Size(max = 2000) String body) {
    }

    @GetMapping("/tickets")
    public List<SupportService.TicketView> tickets(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) String status) {
        return support.list(user, status, null, null);
    }

    @PostMapping("/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> open(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody TicketRequest r) {
        return Map.of("id", support.open(user, r.message(), r.orderId(), r.topic()));
    }

    @GetMapping("/tickets/{id}")
    public SupportService.TicketView ticket(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return support.open(user, id);
    }

    @PostMapping("/tickets/{id}/messages")
    public SupportService.TicketView send(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @Valid @RequestBody MessageRequest r) {
        support.send(user, id, r.body());
        return support.open(user, id);
    }

    @GetMapping("/returns")
    public List<ReturnService.ReturnView> returns(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) ReturnStatus status) {
        return returns.list(user, status);
    }

    @PostMapping("/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnService.ReturnView request(@AuthenticationPrincipal AuthUser user, @RequestBody ReturnService.Draft d) {
        return returns.one(user, returns.request(user, d));
    }

    @GetMapping("/returns/{id}")
    public ReturnService.ReturnView one(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return returns.one(user, id);
    }

    @GetMapping("/compensations")
    public List<CompensationService.CompensationView> compensations(@AuthenticationPrincipal AuthUser user) {
        return compensations.list(user, null);
    }
}
