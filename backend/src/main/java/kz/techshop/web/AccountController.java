package kz.techshop.web;

import kz.techshop.domain.Address;
import kz.techshop.security.AuthUser;
import kz.techshop.service.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Personal area: addresses, bonus account, loyalty level, personal offers, notifications, stock alerts. */
@RestController
@RequestMapping("/api")
public class AccountController {
    private final AccountService accounts;
    private final BonusService bonus;
    private final LoyaltyService loyalty;
    private final PricingService pricing;
    private final NotificationService notifications;
    private final SupportService support;
    private final CartService cart;

    public AccountController(AccountService accounts, BonusService bonus, LoyaltyService loyalty, PricingService pricing,
                             NotificationService notifications, SupportService support, CartService cart) {
        this.accounts = accounts;
        this.bonus = bonus;
        this.loyalty = loyalty;
        this.pricing = pricing;
        this.notifications = notifications;
        this.support = support;
        this.cart = cart;
    }

    public record Summary(AccountService.Profile user, long balance, LoyaltyService.Status loyalty, long unreadNotifications,
                          SupportService.Counters support) {
    }

    /** Header badges and profile data in one call. Also announces newly available campaigns. */
    @GetMapping("/account/summary")
    public Summary summary(@AuthenticationPrincipal AuthUser user) {
        if (!user.admin()) pricing.discoverOffers(user);
        return new Summary(accounts.profile(user.id()), bonus.balance(user.id()), loyalty.status(user.id()),
                notifications.unread(user.id()), support.counters(user));
    }

    @GetMapping("/account/bonus")
    public List<BonusService.EntryView> bonusHistory(@AuthenticationPrincipal AuthUser user) {
        return bonus.history(user.id());
    }

    @GetMapping("/account/personal-offers")
    public List<PricingService.OfferView> personalOffers(@AuthenticationPrincipal AuthUser user) {
        return pricing.personalOffers(user.id());
    }

    @GetMapping("/addresses")
    public List<Address> addresses(@AuthenticationPrincipal AuthUser user) {
        return accounts.addresses(user.id());
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public Address addAddress(@AuthenticationPrincipal AuthUser user, @RequestBody AccountService.AddressFields f) {
        return accounts.saveAddress(user.id(), f, null);
    }

    @PutMapping("/addresses/{id}")
    public Address updateAddress(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestBody AccountService.AddressFields f) {
        return accounts.saveAddress(user.id(), f, id);
    }

    @PutMapping("/addresses/{id}/main")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setMain(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        accounts.setMainAddress(user.id(), id);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        accounts.deleteAddress(user.id(), id);
    }

    @GetMapping("/notifications")
    public List<NotificationService.NotificationView> notifications(@AuthenticationPrincipal AuthUser user) {
        return notifications.list(user.id());
    }

    @PutMapping("/notifications/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void readAll(@AuthenticationPrincipal AuthUser user) {
        notifications.markRead(user.id(), null);
    }

    @PutMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        notifications.markRead(user.id(), id);
    }

    @PostMapping("/products/{id}/stock-alert")
    public Map<String, Boolean> stockAlert(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return Map.of("subscribed", cart.toggleStockAlert(user, id));
    }
}
