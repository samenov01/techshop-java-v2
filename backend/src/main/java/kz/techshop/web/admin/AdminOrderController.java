package kz.techshop.web.admin;

import kz.techshop.domain.ItemCondition;
import kz.techshop.domain.ReturnStatus;
import kz.techshop.domain.Stage;
import kz.techshop.security.AuthUser;
import kz.techshop.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Administrator: order pipeline, returns and compensations. */
@RestController
@RequestMapping("/api/admin")
public class AdminOrderController {
    private final OrderService orders;
    private final ReturnService returns;
    private final CompensationService compensations;

    public AdminOrderController(OrderService orders, ReturnService returns, CompensationService compensations) {
        this.orders = orders;
        this.returns = returns;
        this.compensations = compensations;
    }

    public record StageRequest(Stage expected) {
    }

    public record ReturnActionRequest(String note, ItemCondition condition) {
    }

    @GetMapping("/orders")
    public List<OrderService.OrderView> orders(@RequestParam(required = false) Stage stage, @RequestParam(required = false) String q) {
        return orders.all(stage, q);
    }

    @GetMapping("/orders/{id}")
    public OrderService.OrderView order(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return orders.one(user, id);
    }

    @PostMapping("/orders/{id}/advance")
    public OrderService.OrderView advance(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                          @RequestBody(required = false) StageRequest r) {
        orders.advance(user, id, r == null ? null : r.expected());
        return orders.one(user, id);
    }

    @PostMapping("/orders/{id}/cancel")
    public OrderService.OrderView cancel(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                         @RequestBody(required = false) StageRequest r) {
        orders.cancel(user, id, r == null ? null : r.expected());
        return orders.one(user, id);
    }

    @PostMapping("/orders/{id}/pay")
    public OrderService.OrderView pay(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        orders.pay(user, id);
        return orders.one(user, id);
    }

    @GetMapping("/returns")
    public List<ReturnService.ReturnView> returns(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) ReturnStatus status) {
        return returns.list(user, status);
    }

    @GetMapping("/returns/{id}")
    public ReturnService.ReturnView one(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return returns.one(user, id);
    }

    /** action: review, approve, reject, await, receive, refund or replace. */
    @PostMapping("/returns/{id}/{action}")
    public ReturnService.ReturnView process(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                            @PathVariable ReturnService.Action action, @RequestBody(required = false) ReturnActionRequest r) {
        returns.process(user, id, action, r == null ? null : r.note(), r == null ? null : r.condition());
        return returns.one(user, id);
    }

    @GetMapping("/compensations")
    public List<CompensationService.CompensationView> compensations(@AuthenticationPrincipal AuthUser user,
                                                                    @RequestParam(required = false) Long userId) {
        return compensations.list(user, userId);
    }

    @PostMapping("/compensations")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> grant(@AuthenticationPrincipal AuthUser user, @RequestBody CompensationService.Draft d) {
        return Map.of("id", compensations.grant(user, d));
    }
}
