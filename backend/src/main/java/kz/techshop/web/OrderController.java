package kz.techshop.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import kz.techshop.domain.Stage;
import kz.techshop.security.AuthUser;
import kz.techshop.service.OrderService;
import kz.techshop.service.PricingService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** The customer's orders: checkout, history, cancellation, demo payment and reviews. */
@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    /** signature is the one returned by POST /api/quote: the order is placed only for that exact total. */
    public record PlaceRequest(@NotNull @Valid PricingService.Checkout checkout, @NotBlank String signature) {
    }

    public record StageRequest(Stage expected) {
    }

    public record ReviewRequest(@NotNull Long productId, @Min(1) @Max(5) int rating, @NotBlank @Size(max = 2000) String text) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderService.OrderView place(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody PlaceRequest r) {
        Long id = orders.placeOrder(user, r.checkout(), r.signature());
        return orders.one(user, id);
    }

    @GetMapping
    public List<OrderService.OrderView> mine(@AuthenticationPrincipal AuthUser user) {
        return orders.mine(user);
    }

    @GetMapping("/{id}")
    public OrderService.OrderView one(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return orders.one(user, id);
    }

    @PostMapping("/{id}/cancel")
    public OrderService.OrderView cancel(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                         @RequestBody(required = false) StageRequest r) {
        orders.cancel(user, id, r == null ? null : r.expected());
        return orders.one(user, id);
    }

    /** Simulated card payment of an unpaid order. */
    @PostMapping("/{id}/pay")
    public OrderService.OrderView pay(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        orders.pay(user, id);
        return orders.one(user, id);
    }

    @PostMapping("/{id}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> review(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @Valid @RequestBody ReviewRequest r) {
        return Map.of("id", orders.review(user, id, r.productId(), r.rating(), r.text()));
    }
}
