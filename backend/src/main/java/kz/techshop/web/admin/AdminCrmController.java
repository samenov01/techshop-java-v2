package kz.techshop.web.admin;

import kz.techshop.domain.OfferSource;
import kz.techshop.domain.TicketPriority;
import kz.techshop.domain.TicketStatus;
import kz.techshop.domain.TicketTopic;
import kz.techshop.security.AuthUser;
import kz.techshop.service.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Administrator: customers, reviews, support conversations and the audit journal. */
@RestController
@RequestMapping("/api/admin")
public class AdminCrmController {
    private final CrmService crm;
    private final ReviewAdminService reviews;
    private final SupportService support;
    private final PricingService pricing;

    public AdminCrmController(CrmService crm, ReviewAdminService reviews, SupportService support, PricingService pricing) {
        this.crm = crm;
        this.reviews = reviews;
        this.support = support;
        this.pricing = pricing;
    }

    public record NoteRequest(String body) {
    }

    public record ReplyRequest(String body) {
    }

    public record MessageRequest(String body) {
    }

    public record TicketUpdate(TicketStatus status, TicketPriority priority) {
    }

    @GetMapping("/customers")
    public List<CrmService.Customer> customers(@RequestParam(required = false) String q, @RequestParam(required = false) String sort) {
        return crm.customers(q, sort);
    }

    @GetMapping("/customers/{id}")
    public CrmService.Card customer(@PathVariable Long id) {
        return crm.card(id);
    }

    @PostMapping("/customers/{id}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    public void note(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody NoteRequest r) {
        crm.addNote(user, id, r.body());
    }

    @PostMapping("/customers/{id}/offers")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> personalOffer(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                           @RequestBody PricingService.PersonalOfferDraft d) {
        var draft = new PricingService.PersonalOfferDraft(id, d.code(), d.effect(), d.amount(), d.itemScope(), d.itemTarget(), d.minimum(),
                d.starts(), d.ends(), d.maxUses(), d.singleUse(), d.active(), d.title());
        return Map.of("id", pricing.createPersonalOffer(user.id(), draft, OfferSource.PERSONAL));
    }

    @GetMapping("/reviews")
    public List<ReviewAdminService.AdminReview> reviews(@RequestParam(required = false) String reply, @RequestParam(required = false) String tone,
                                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                        @RequestParam(required = false) Long productId, @RequestParam(required = false) Integer rating,
                                                        @RequestParam(required = false) String sort) {
        return reviews.list(new ReviewAdminService.Filter(reply, tone, from, to, productId, rating, sort));
    }

    @PutMapping("/reviews/{id}/reply")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reply(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody ReplyRequest r) {
        reviews.saveReply(user, id, r.body());
    }

    @DeleteMapping("/reviews/{id}/reply")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteReply(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        reviews.deleteReply(user, id);
    }

    @GetMapping("/tickets")
    public List<SupportService.TicketView> tickets(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) TicketTopic topic, @RequestParam(required = false) Long userId) {
        return support.list(user, status, topic, userId);
    }

    @GetMapping("/tickets/{id}")
    public SupportService.TicketView ticket(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return support.open(user, id);
    }

    @PostMapping("/tickets/{id}/messages")
    public SupportService.TicketView send(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody MessageRequest r) {
        support.send(user, id, r.body());
        return support.open(user, id);
    }

    @PutMapping("/tickets/{id}")
    public SupportService.TicketView update(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody TicketUpdate r) {
        support.update(user, id, r.status(), r.priority());
        return support.open(user, id);
    }

    @GetMapping("/audit")
    public List<CrmService.AuditRow> audit(@RequestParam(required = false) String action, @RequestParam(required = false) String entity,
                                           @RequestParam(required = false) String q) {
        return crm.auditLog(action, entity, q);
    }
}
