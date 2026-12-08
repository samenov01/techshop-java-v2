package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.common.Cities;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import kz.techshop.security.Owner;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

import static kz.techshop.common.BusinessException.need;

/**
 * Checkout and the order life cycle. placeOrder is the critical section of the shop: it locks the
 * product rows, re-checks stock and writes the order, its lines, the stock movements and the bonus
 * entries in one transaction. Two shoppers can never buy the same last unit.
 */
@Service
public class OrderService {
    static final List<Stage> COURIER_ROUTE = List.of(Stage.CREATED, Stage.CONFIRMED, Stage.PACKING, Stage.COURIER_HANDED,
            Stage.IN_TRANSIT, Stage.DELIVERED);
    static final List<Stage> PICKUP_ROUTE = List.of(Stage.CREATED, Stage.CONFIRMED, Stage.PACKING, Stage.DELIVERED);

    private final OrderRepository orders;
    private final OfferUseRepository offerUses;
    private final ReviewRepository reviews;
    private final ReturnRequestRepository returns;
    private final AddressRepository addresses;
    private final BonusEntryRepository bonusEntries;
    private final CartService cart;
    private final PricingService pricing;
    private final StockService stock;
    private final BonusService bonus;
    private final LoyaltyService loyalty;
    private final SettingsService settings;
    private final NotificationService notifications;
    private final AuditService audit;
    private final AccountService accounts;
    private final EntityManager em;
    private final JsonMapper json;
    private final Clock clock;

    public OrderService(OrderRepository orders, OfferUseRepository offerUses, ReviewRepository reviews, ReturnRequestRepository returns,
                        AddressRepository addresses, BonusEntryRepository bonusEntries, CartService cart, PricingService pricing,
                        StockService stock, BonusService bonus, LoyaltyService loyalty, SettingsService settings,
                        NotificationService notifications, AuditService audit, AccountService accounts, EntityManager em,
                        JsonMapper json, Clock clock) {
        this.orders = orders;
        this.offerUses = offerUses;
        this.reviews = reviews;
        this.returns = returns;
        this.addresses = addresses;
        this.bonusEntries = bonusEntries;
        this.cart = cart;
        this.pricing = pricing;
        this.stock = stock;
        this.bonus = bonus;
        this.loyalty = loyalty;
        this.settings = settings;
        this.notifications = notifications;
        this.audit = audit;
        this.accounts = accounts;
        this.em = em;
        this.json = json;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- quote & checkout

    @Transactional(readOnly = true)
    public PricingService.Quote quote(Owner owner, PricingService.Checkout in) {
        return pricing.quote(owner.user(), cart.lines(owner.key()), in);
    }

    /**
     * Places an order from the shopper's cart.
     * 1. Locks the cart products (SELECT ... FOR UPDATE, in id order) and reloads their stock.
     * 2. Re-checks availability and recomputes the quote on the server.
     * 3. Refuses if the total differs from what the shopper confirmed (quoteChanged).
     * 4. Writes the order and moves stock; the CHECK (stock >= 0) constraint is the last guard.
     */
    @Transactional
    public Long placeOrder(AuthUser actor, PricingService.Checkout in, String expectedSignature) {
        need(Cities.known(in.city()), "invalidAddress");
        User user = accounts.user(actor.id());
        need(user.getRole() == Role.CUSTOMER, "customerOnly");
        String ownerKey = Owner.userKey(user.getId());

        List<Long> ids = em.createQuery("select c.product.id from CartItem c where c.ownerKey = :o", Long.class)
                .setParameter("o", ownerKey).getResultList();
        need(!ids.isEmpty(), "emptyCart");
        stock.lock(ids);

        List<PricingService.CartLine> lines = cart.lines(ownerKey);
        need(!lines.isEmpty(), "emptyCart");
        need(lines.size() == ids.size(), "stock");
        for (PricingService.CartLine line : lines) need(line.product().getStock() >= line.quantity(), "stock");

        PricingService.Quote q = pricing.quote(actor, lines, in);
        need(q.signature().equals(expectedSignature), "quoteChanged");
        need(in.tender() != Tender.BONUS_PAYMENT || (q.total() == 0 && in.spend() > 0), "bonusLimit");

        String snapshot = null;
        if (in.method() == DeliveryMethod.COURIER) {
            Address a = in.addressId() == null ? null : addresses.findByIdAndUserId(in.addressId(), user.getId()).orElse(null);
            need(a != null && a.getCity().equals(in.city()), "invalidAddress");
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("city", a.getCity());
            fields.put("street", a.getStreet());
            fields.put("house", a.getHouse());
            fields.put("apartment", a.getApartment());
            fields.put("entrance", a.getEntrance());
            fields.put("floor", a.getFloor());
            fields.put("note", a.getNote());
            snapshot = json.writeValueAsString(fields);
        }

        Instant now = clock.instant();
        Order order = new Order();
        order.setUser(user);
        order.setCreatedAt(now);
        order.setBuyer(user.getName());
        order.setStatus(OrderStatus.NEW);
        order.setPayment(in.tender() == Tender.CASH && q.total() > 0 ? Payment.UNPAID : Payment.PAID);
        order.setTotal(q.total());
        order.setCity(in.city());
        order.setAddress(snapshot);
        order.setMethod(in.method());
        order.setEta(q.eta());
        order.setTender(in.tender());
        order.setGoods(q.goods());
        order.setCouponDiscount(q.discount());
        order.setFee(q.fee());
        order.setSpent(in.spend());
        order.setEarn(q.earn());
        order.setGift(q.gift());
        order.setCouponCode(q.code());
        order.setStage(Stage.CREATED);
        order.setBonusRate(q.rate());
        order.setAutoDiscount(q.autoDiscount());
        LoyaltyLevel level = loyalty.status(user.getId()).level();
        order.setLoyaltyLevel(level == null ? null : level.getCode());
        int index = 0;
        for (PricingService.QuoteLine l : q.lines()) {
            OrderLine line = new OrderLine();
            line.setOrder(order);
            line.setSortOrder(index++);
            line.setProductId(l.productId());
            line.setName(l.name());
            line.setQuantity(l.quantity());
            line.setUnitPrice(l.unitPrice());
            line.setListPrice(l.listPrice());
            line.setUnitCost(l.unitCost());
            line.setCouponShare(l.couponShare());
            line.setBonusShare(l.bonusShare());
            order.getLines().add(line);
        }
        orders.save(order);
        Long id = order.getId();
        for (PricingService.QuoteLine l : q.lines()) {
            stock.move(StockService.Move.of(l.productId(), -l.quantity(), MovementKind.SALE, id, user.getId()));
        }
        for (Long offer : q.used()) {
            OfferUse use = new OfferUse();
            use.setOfferId(offer);
            use.setOrderId(id);
            offerUses.save(use);
        }
        ledger(order, "spentBonus", -in.spend(), 0);
        if (!q.code().isEmpty()) notifications.notify(user.getId(), "couponUsed", q.code(), NotificationService.route("order", id));
        history(order, Stage.CREATED, now);
        notifications.notifyAdmins("newOrder", "#" + id + " · " + user.getName(), NotificationService.route("order", id), "newOrder:" + id);
        cart.clear(ownerKey);
        return id;
    }

    /** Order-linked bonus entry; its key makes a second credit for the same reason impossible. */
    private void ledger(Order order, String reason, long amount, long ref) {
        if (amount == 0) return;
        Long userId = order.userId();
        bonus.credit(userId, amount, reason, "order:" + order.getId() + ":" + reason + ":" + ref, order.getId(), ref, false);
        notifications.notify(userId, reason, String.valueOf(order.getId()), NotificationService.route("loyalty", null));
    }

    private void history(Order order, Stage stage, Instant now) {
        OrderStatusEntry entry = new OrderStatusEntry();
        entry.setOrder(order);
        entry.setStage(stage);
        entry.setCreatedAt(now);
        order.getHistory().add(entry);
        notifications.notify(order.userId(), stage.code(), String.valueOf(order.getId()), NotificationService.route("order", order.getId()));
    }

    // ---------------------------------------------------------------- status changes

    private Order owned(AuthUser actor, Long id) {
        Order order = orders.lock(id).orElseThrow(() -> new BusinessException("orderMissing"));
        need(actor.admin() || order.userId().equals(actor.id()), "orderMissing");
        return order;
    }

    /**
     * Cancels an order before it is packed. Stock comes back, spent bonuses are returned and a paid
     * order is marked refunded. expected protects against acting on an outdated screen.
     */
    @Transactional
    public void cancel(AuthUser actor, Long id, Stage expected) {
        Order order = owned(actor, id);
        if (order.getStage() == Stage.CANCELLED) return;
        need(expected == null || order.getStage() == expected, "orderClosed");
        need(order.getStage() == Stage.CREATED || order.getStage() == Stage.CONFIRMED, "orderClosed");
        Stage before = order.getStage();
        Instant now = clock.instant();
        for (OrderLine line : order.getLines()) {
            stock.move(StockService.Move.of(line.getProductId(), line.getQuantity(), MovementKind.CANCEL, id, actor.id()));
        }
        ledger(order, "returnedBonus", order.getSpent(), 0);
        if (order.getPayment() == Payment.PAID) order.setPayment(Payment.REFUNDED);
        order.setStage(Stage.CANCELLED);
        order.setStatus(OrderStatus.CANCELLED);
        history(order, Stage.CANCELLED, now);
        if (actor.admin()) audit.record(actor.id(), "orderStatus", "order", id, before.code(), Stage.CANCELLED.code(), "");
    }

    /** Administrator: moves an order to its next fulfilment stage. Delivery credits the bonuses. */
    @Transactional
    public void advance(AuthUser actor, Long id, Stage expected) {
        need(actor.admin(), "adminOnly");
        Order order = owned(actor, id);
        need(expected == null || order.getStage() == expected, "orderClosed");
        List<Stage> route = order.getMethod() == DeliveryMethod.PICKUP ? PICKUP_ROUTE : COURIER_ROUTE;
        int index = route.indexOf(order.getStage());
        need(index >= 0 && index < route.size() - 1, "orderClosed");
        Stage next = route.get(index + 1);
        Stage before = order.getStage();
        Instant now = clock.instant();
        order.setStatus(next == Stage.DELIVERED ? OrderStatus.COMPLETED
                : next == Stage.COURIER_HANDED || next == Stage.IN_TRANSIT ? OrderStatus.SHIPPED : OrderStatus.CONFIRMED);
        order.setStage(next);
        if (next == Stage.DELIVERED) {
            order.setPayment(Payment.PAID);
            ledger(order, "purchaseBonus", order.getEarn(), 0);
            ledger(order, "campaignBonus", order.getGift(), 0);
        }
        audit.record(actor.id(), "orderStatus", "order", id, before.code(), next.code(), "");
        history(order, next, now);
        if (next == Stage.DELIVERED) {
            em.flush();
            loyalty.checkLevelUp(order.userId());
        }
    }

    /** Simulated online payment of an unpaid (cash) order. No real payment system is involved. */
    @Transactional
    public void pay(AuthUser actor, Long id) {
        Order order = owned(actor, id);
        need(order.getStage() != Stage.CANCELLED && order.getStage() != Stage.DELIVERED, "orderClosed");
        need(order.getPayment() == Payment.UNPAID, "orderClosed");
        order.setPayment(Payment.PAID);
        order.setTender(Tender.CARD_DEMO);
        notifications.notify(order.userId(), "paid", String.valueOf(id), NotificationService.route("order", id));
        if (actor.admin()) audit.record(actor.id(), "orderPayment", "order", id, Payment.UNPAID.code(), Payment.PAID.code(), "");
    }

    // ---------------------------------------------------------------- reviews

    /** A verified review for a product of the shopper's delivered order; rewarded once per purchase. */
    @Transactional
    public Long review(AuthUser actor, Long orderId, Long productId, int rating, String text) {
        Order order = orders.findById(orderId).orElse(null);
        need(order != null && order.userId().equals(actor.id()) && order.getStage() == Stage.DELIVERED
                && order.getLines().stream().anyMatch(l -> l.getProductId().equals(productId)), "reviewEligibility");
        need(!reviews.existsByOrderIdAndProductId(orderId, productId), "reviewExists");
        String body = text == null ? "" : text.trim();
        need(rating >= 1 && rating <= 5 && !body.isEmpty() && body.length() <= 2000, "invalidReview");
        Review r = new Review();
        r.setProductId(productId);
        r.setUserId(actor.id());
        r.setOrderId(orderId);
        r.setAuthor(accounts.user(actor.id()).getName());
        r.setRating(rating);
        r.setBody(body);
        r.setCreatedAt(clock.instant());
        reviews.save(r);
        // The reward never depends on the rating, and the ledger key allows it once per purchase.
        ledger(order, "reviewReward", settings.number("reviewBonus", 0), productId);
        Map<String, Object> route = NotificationService.route("adminReviews", r.getId());
        notifications.notifyAdmins("newReview", "★" + rating + " · #" + orderId, route, "newReview:" + r.getId());
        if (rating <= 2) notifications.notifyAdmins("negativeReview", "★" + rating + " · #" + orderId, route, "negativeReview:" + r.getId());
        return r.getId();
    }

    // ---------------------------------------------------------------- reads

    public record LineView(Long productId, String name, int quantity, long unitPrice, long listPrice, long couponShare,
                           long bonusShare, String image, boolean reviewed, int returnable) {
    }

    public record HistoryView(Stage stage, String at) {
    }

    public record Savings(Long original, Long automatic, long coupon, long bonusSpent, long fee, long paid, long purchaseBonus,
                          boolean purchaseBonusExpected, long reviewBonus, long campaignBonus, long compensationBonus,
                          Long moneySaved, long bonusEarned, Long potential, int rate, String level) {
    }

    public record OrderView(Long id, String createdAt, String buyer, Long userId, OrderStatus status, Payment payment, long total,
                            String city, Map<String, String> address, DeliveryMethod method, String eta, Tender tender, long goods,
                            long couponDiscount, long fee, long spent, long earn, long gift, String couponCode, Stage stage,
                            List<Stage> route, List<LineView> lines, List<HistoryView> history, Savings savings, int itemCount) {
    }

    @Transactional(readOnly = true)
    public List<OrderView> mine(AuthUser actor) {
        return orders.findByUserIdOrderByIdDesc(actor.id()).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public OrderView one(AuthUser actor, Long id) {
        Order order = orders.findById(id).orElseThrow(() -> new BusinessException("orderMissing"));
        need(actor.admin() || order.userId().equals(actor.id()), "orderMissing");
        return view(order);
    }

    @Transactional(readOnly = true)
    public List<OrderView> all(Stage stage, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return orders.findAllByOrderByIdDesc().stream()
                .filter(o -> stage == null || o.getStage() == stage)
                .filter(o -> q.isEmpty() || String.valueOf(o.getId()).equals(q.replace("#", ""))
                        || o.getBuyer().toLowerCase(Locale.ROOT).contains(q) || o.getCity().toLowerCase(Locale.ROOT).contains(q))
                .map(this::view).toList();
    }

    @SuppressWarnings("unchecked")
    OrderView view(Order o) {
        Set<Long> reviewed = new HashSet<>();
        reviews.findByOrderId(o.getId()).forEach(r -> reviewed.add(r.getProductId()));
        Map<Long, Integer> requested = new HashMap<>();
        for (ReturnRequest r : returns.findByOrderId(o.getId())) {
            if (r.getStatus() != ReturnStatus.REJECTED) requested.merge(r.getProductId(), r.getQuantity(), Integer::sum);
        }
        Map<Long, String> images = new HashMap<>();
        if (!o.getLines().isEmpty()) {
            for (Object[] r : em.createQuery("select p.id, p.image from Product p where p.id in :ids", Object[].class)
                    .setParameter("ids", o.getLines().stream().map(OrderLine::getProductId).toList()).getResultList()) {
                if (r[1] != null) images.put((Long) r[0], "/img/products/" + r[1]);
            }
        }
        boolean delivered = o.getStage() == Stage.DELIVERED;
        List<LineView> lines = o.getLines().stream().map(l -> new LineView(l.getProductId(), l.getName(), l.getQuantity(),
                l.getUnitPrice(), l.getListPrice(), l.getCouponShare(), l.getBonusShare(), images.get(l.getProductId()),
                reviewed.contains(l.getProductId()),
                delivered ? Math.max(0, l.getQuantity() - requested.getOrDefault(l.getProductId(), 0)) : 0)).toList();
        Map<String, String> address = o.getAddress() == null || "null".equals(o.getAddress()) ? null : json.readValue(o.getAddress(), Map.class);
        return new OrderView(o.getId(), o.getCreatedAt().toString(), o.getBuyer(), o.userId(), o.getStatus(), o.getPayment(),
                o.getTotal(), o.getCity(), address, o.getMethod(), o.getEta().toString(), o.getTender(), o.getGoods(),
                o.getCouponDiscount(), o.getFee(), o.getSpent(), o.getEarn(), o.getGift(), o.getCouponCode(), o.getStage(),
                o.getMethod() == DeliveryMethod.PICKUP ? PICKUP_ROUTE : COURIER_ROUTE, lines,
                o.getHistory().stream().map(h -> new HistoryView(h.getStage(), h.getCreatedAt().toString())).toList(),
                savings(o), o.getLines().stream().mapToInt(OrderLine::getQuantity).sum());
    }

    /**
     * "Your savings" from the values frozen at checkout. Money saved and bonuses earned are kept
     * apart: bonuses are not money.
     */
    private Savings savings(Order o) {
        long original = o.getLines().stream().mapToLong(l -> l.getListPrice() * l.getQuantity()).sum();
        long automatic = o.getAutoDiscount();
        Map<String, Long> sums = new HashMap<>();
        for (BonusEntry e : bonusEntries.findByOrderId(o.getId())) sums.merge(e.getReason(), e.getAmount(), Long::sum);
        boolean delivered = o.getStage() == Stage.DELIVERED;
        boolean cancelled = o.getStatus() == OrderStatus.CANCELLED;
        long purchase = delivered ? sums.getOrDefault("purchaseBonus", 0L) : cancelled ? 0 : o.getEarn();
        long campaign = delivered ? sums.getOrDefault("campaignBonus", 0L) : cancelled ? 0 : o.getGift();
        long review = sums.getOrDefault("reviewReward", 0L);
        long compensation = sums.getOrDefault("compensation", 0L);
        long saved = automatic + o.getCouponDiscount();
        long earned = purchase + campaign + review + compensation;
        return new Savings(original, automatic, o.getCouponDiscount(), o.getSpent(), o.getFee(), o.getTotal(), purchase,
                !delivered && !cancelled, review, campaign, compensation, saved, earned, saved + earned, o.getBonusRate(), o.getLoyaltyLevel());
    }
}
