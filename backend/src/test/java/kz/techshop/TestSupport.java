package kz.techshop;

import kz.techshop.domain.*;
import kz.techshop.repository.ProductRepository;
import kz.techshop.repository.UserRepository;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import kz.techshop.service.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.concurrent.atomic.AtomicInteger;

/** Shared helpers: fresh customers, stock set to an exact value, cart and checkout shortcuts. */
public abstract class TestSupport {
    private static final AtomicInteger counter = new AtomicInteger();

    @Autowired protected AccountService accounts;
    @Autowired protected CartService cart;
    @Autowired protected OrderService orders;
    @Autowired protected InventoryService inventory;
    @Autowired protected ProductRepository products;
    @Autowired protected UserRepository users;

    protected AuthUser newCustomer() {
        int n = counter.incrementAndGet();
        User u = accounts.create("Test " + n, "test" + n + "-" + System.nanoTime() + "@example.com", "+77010000000", "Password1", Role.CUSTOMER);
        accounts.saveAddress(u.getId(), new AccountService.AddressFields("Алматы", "Абая", "1", "", "", "", ""), null);
        return AuthUser.of(u);
    }

    protected AuthUser admin() {
        return AuthUser.of(users.findByEmail(AccountService.ADMIN_EMAIL).orElseThrow());
    }

    /** Sets sellable stock to an exact value through the journaled adjustment operation. */
    protected void setStock(long productId, int value) {
        int current = products.findById(productId).orElseThrow().getStock();
        if (current != value) inventory.adjustStock(admin(), productId, InventoryService.Operation.ADJUSTMENT, value - current, "test setup");
    }

    protected int stock(long productId) {
        return products.findById(productId).orElseThrow().getStock();
    }

    protected PricingService.Checkout pickup(String code) {
        return new PricingService.Checkout(code, 0, "Алматы", DeliveryMethod.PICKUP, null, Tender.CARD_DEMO);
    }

    protected Long buy(AuthUser user, long productId, int quantity, String code) {
        cart.setQuantity(Owner.ofUser(user), productId, quantity);
        PricingService.Checkout checkout = pickup(code);
        String signature = orders.quote(Owner.ofUser(user), checkout).signature();
        return orders.placeOrder(user, checkout, signature);
    }
}
