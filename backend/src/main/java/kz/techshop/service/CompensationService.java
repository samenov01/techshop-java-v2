package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.common.Shop;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

import static kz.techshop.common.BusinessException.need;

/**
 * Goodwill compensation granted by an administrator: bonuses, a personal coupon, free delivery,
 * a replacement or a refund. Everything happens in one transaction or not at all; the request key
 * of the form makes a double submit harmless.
 */
@Service
public class CompensationService {
    private static final Pattern KEY = Pattern.compile("^[\\w-]{6,64}$");

    private final CompensationRepository compensations;
    private final UserRepository users;
    private final OrderRepository orders;
    private final TicketRepository tickets;
    private final OfferRepository offers;
    private final BonusService bonus;
    private final PricingService pricing;
    private final ReturnService returns;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public CompensationService(CompensationRepository compensations, UserRepository users, OrderRepository orders,
                               TicketRepository tickets, OfferRepository offers, BonusService bonus, PricingService pricing,
                               ReturnService returns, NotificationService notifications, AuditService audit, Clock clock) {
        this.compensations = compensations;
        this.users = users;
        this.orders = orders;
        this.tickets = tickets;
        this.offers = offers;
        this.bonus = bonus;
        this.pricing = pricing;
        this.returns = returns;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    public record Draft(Long userId, CompensationKind kind, long amount, String reason, Long orderId, Long ticketId,
                        Long productId, Integer quantity, String requestKey) {
    }

    @Transactional
    public Long grant(AuthUser admin, Draft d) {
        need(admin.admin(), "adminOnly");
        need(d.kind() != null, "invalidCompensation");
        String reason = d.reason() == null ? "" : d.reason().trim();
        need(reason.length() >= 3 && reason.length() <= 500, "reasonRequired");
        need(d.requestKey() != null && KEY.matcher(d.requestKey()).matches(), "invalidCompensation");
        need(!compensations.existsByRequestKey(d.requestKey()), "duplicateOperation");
        User customer = d.userId() == null ? null : users.findById(d.userId()).orElse(null);
        need(customer != null && customer.getRole() == Role.CUSTOMER, "customerMissing");
        if (d.orderId() != null) need(orders.findByIdAndUserId(d.orderId(), d.userId()).isPresent(), "orderMissing");
        if (d.ticketId() != null) need(tickets.findById(d.ticketId()).filter(t -> t.getUser().getId().equals(d.userId())).isPresent(), "ticketMissing");
        long amount = d.amount();
        switch (d.kind()) {
            case BONUS, FIXED_OFFER -> need(amount > 0 && amount <= 10_000_000, "invalidCompensation");
            case PERCENT_OFFER -> need(amount >= 1 && amount <= 50, "invalidCompensation");
            case FREE_DELIVERY -> { }
            case REPLACEMENT, REFUND -> need(d.orderId() != null && d.productId() != null && d.quantity() != null && d.quantity() > 0, "invalidCompensation");
        }
        if (d.orderId() != null || d.ticketId() != null) {
            need(!compensations.duplicate(d.userId(), d.kind(), d.orderId(), d.ticketId()), "compensationExists");
        }
        Compensation c = new Compensation();
        c.setUserId(d.userId());
        c.setAdminId(admin.id());
        c.setOrderId(d.orderId());
        c.setTicketId(d.ticketId());
        c.setKind(d.kind());
        c.setAmount(EnumSet.of(CompensationKind.BONUS, CompensationKind.PERCENT_OFFER, CompensationKind.FIXED_OFFER).contains(d.kind()) ? amount : 0);
        c.setReason(reason);
        c.setRequestKey(d.requestKey());
        c.setCreatedAt(clock.instant());
        compensations.save(c);
        Long id = c.getId();
        Map<String, Object> route = NotificationService.route("loyalty", null);
        switch (d.kind()) {
            case BONUS -> bonus.credit(d.userId(), amount, "compensation", "comp:" + id, d.orderId(), id, false);
            case PERCENT_OFFER, FIXED_OFFER, FREE_DELIVERY -> {
                LocalDate ends = Shop.day(clock.instant()).plusDays(30);
                OfferEffect effect = d.kind() == CompensationKind.PERCENT_OFFER ? OfferEffect.PERCENT
                        : d.kind() == CompensationKind.FIXED_OFFER ? OfferEffect.FIXED : OfferEffect.FREE_DELIVERY;
                Long offerId = pricing.createPersonalOffer(admin.id(), new PricingService.PersonalOfferDraft(d.userId(), "COMP" + id,
                        effect, d.kind() == CompensationKind.FREE_DELIVERY ? 0 : amount, ItemScope.ALL, "", 0, null, ends, 1, true, true,
                        "Compensation #" + id), OfferSource.COMPENSATION);
                c.setOfferId(offerId);
                route = NotificationService.route("personalOffers", null);
            }
            case REPLACEMENT, REFUND -> {
                Long returnId = returns.createApproved(admin.id(), d.userId(), new ReturnService.Draft(d.orderId(), d.productId(),
                        d.quantity(), d.kind() == CompensationKind.REPLACEMENT ? ReturnKind.REPLACEMENT : ReturnKind.REFUND, reason, ""));
                c.setReturnId(returnId);
                route = NotificationService.route("return", returnId);
            }
        }
        notifications.notify(d.userId(), "compensation", "#" + id, route, "compensation:" + id);
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("kind", d.kind());
        value.put("amount", amount);
        value.put("orderId", d.orderId());
        value.put("ticketId", d.ticketId());
        audit.record(admin.id(), "compensation", "user", d.userId(), null, value, reason);
        return id;
    }

    public record CompensationView(Long id, Long userId, String customer, Long orderId, Long ticketId, CompensationKind kind,
                                   long amount, String reason, String status, Long offerId, String code, Long returnId, String createdAt) {
    }

    @Transactional(readOnly = true)
    public List<CompensationView> list(AuthUser actor, Long userId) {
        Long owner = actor.admin() ? userId : actor.id();
        List<Compensation> all = owner == null ? compensations.findAllByOrderByIdDesc() : compensations.findByUserIdOrderByIdDesc(owner);
        return all.stream().map(c -> new CompensationView(c.getId(), c.getUserId(),
                users.findById(c.getUserId()).map(User::getName).orElse(""), c.getOrderId(), c.getTicketId(), c.getKind(), c.getAmount(),
                c.getReason(), c.getStatus(), c.getOfferId(),
                c.getOfferId() == null ? null : offers.findById(c.getOfferId()).map(Offer::getCode).orElse(null),
                c.getReturnId(), c.getCreatedAt().toString())).toList();
    }
}
