package kz.techshop.web;

import kz.techshop.security.Owner;
import kz.techshop.service.CartService;
import kz.techshop.service.OrderService;
import kz.techshop.service.PricingService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Cart, favorites, comparison and the checkout quote. Work for guests (X-Guest-Id) and accounts. */
@RestController
@RequestMapping("/api")
public class ShoppingController {
    private final CartService cart;
    private final OrderService orders;

    public ShoppingController(CartService cart, OrderService orders) {
        this.cart = cart;
        this.orders = orders;
    }

    public record AddRequest(Long productId, Integer quantity) {
    }

    public record QuantityRequest(int quantity) {
    }

    @GetMapping("/cart")
    public CartService.CartView cart(Owner owner) {
        return cart.view(owner);
    }

    @PostMapping("/cart")
    public CartService.CartView add(Owner owner, @RequestBody AddRequest r) {
        cart.add(owner, r.productId(), r.quantity() == null ? 1 : r.quantity());
        return cart.view(owner);
    }

    @PutMapping("/cart/{productId}")
    public CartService.CartView setQuantity(Owner owner, @PathVariable Long productId, @RequestBody QuantityRequest r) {
        cart.setQuantity(owner, productId, r.quantity());
        return cart.view(owner);
    }

    @DeleteMapping("/cart/{productId}")
    public CartService.CartView remove(Owner owner, @PathVariable Long productId) {
        cart.setQuantity(owner, productId, 0);
        return cart.view(owner);
    }

    @DeleteMapping("/cart")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clear(Owner owner) {
        cart.clear(owner.key());
    }

    /** Full price calculation of the current cart for the chosen city, delivery, coupon and bonuses. */
    @PostMapping("/quote")
    public PricingService.Quote quote(Owner owner, @RequestBody PricingService.Checkout checkout) {
        return orders.quote(owner, checkout);
    }

    @GetMapping("/favorites")
    public List<Long> favorites(Owner owner) {
        return cart.favorites(owner);
    }

    @PostMapping("/favorites/{productId}")
    public Map<String, Boolean> toggleFavorite(Owner owner, @PathVariable Long productId) {
        return Map.of("favorite", cart.toggleFavorite(owner, productId));
    }

    @GetMapping("/compare")
    public List<Long> comparison(Owner owner) {
        return cart.comparison(owner);
    }

    @PostMapping("/compare/{productId}")
    public List<Long> toggleCompare(Owner owner, @PathVariable Long productId, @RequestParam(defaultValue = "false") boolean replace) {
        return cart.toggleCompare(owner, productId, replace);
    }

    @DeleteMapping("/compare")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearComparison(Owner owner) {
        cart.clearComparison(owner);
    }
}
