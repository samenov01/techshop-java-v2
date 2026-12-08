package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.common.Money;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

import static kz.techshop.common.BusinessException.need;

/**
 * Returns and warranty replacements (demo: no real money moves). The refund of a line uses the
 * prices and coupon/bonus shares frozen in the order; partial returns take cumulative shares, so the
 * parts of an order never add up to more than the whole. Delivery fees are not refunded.
 */
@Service
public class ReturnService {
    public enum Action { REVIEW, APPROVE, REJECT, AWAIT, RECEIVE, REFUND, REPLACE;

        @com.fasterxml.jackson.annotation.JsonValue
        public String code() {
            return kz.techshop.common.Codes.camel(name());
        }
    }

    private static final Map<Action, Set<ReturnStatus>> ALLOWED = Map.of(
            Action.REVIEW, EnumSet.of(ReturnStatus.CREATED),
            Action.APPROVE, EnumSet.of(ReturnStatus.CREATED, ReturnStatus.REVIEWING),
            Action.REJECT, EnumSet.of(ReturnStatus.CREATED, ReturnStatus.REVIEWING),
            Action.AWAIT, EnumSet.of(ReturnStatus.APPROVED),
            Action.RECEIVE, EnumSet.of(ReturnStatus.APPROVED, ReturnStatus.AWAITING_ITEM),
            Action.REFUND, EnumSet.of(ReturnStatus.RECEIVED),
            Action.REPLACE, EnumSet.of(ReturnStatus.RECEIVED));
    private static final Map<Action, ReturnStatus> TARGET = Map.of(
            Action.REVIEW, ReturnStatus.REVIEWING, Action.APPROVE, ReturnStatus.APPROVED, Action.REJECT, ReturnStatus.REJECTED,
            Action.AWAIT, ReturnStatus.AWAITING_ITEM, Action.RECEIVE, ReturnStatus.RECEIVED, Action.REFUND, ReturnStatus.REFUNDED,
            Action.REPLACE, ReturnStatus.REPLACED);

    private final ReturnRequestRepository requests;
    private final OrderRepository orders;
    private final UserRepository users;
    private final ProductRepository products;
    private final StockService stock;
    private final BonusService bonus;
    private final NotificationService notifications;
    private final AuditService audit;
    private final EntityManager em;
    private final Clock clock;

    public ReturnService(ReturnRequestRepository requests, OrderRepository orders, UserRepository users, ProductRepository products,
                         StockService stock, BonusService bonus, NotificationService notifications, AuditService audit,
                         EntityManager em, Clock clock) {
        this.requests = requests;
        this.orders = orders;
        this.users = users;
        this.products = products;
        this.stock = stock;
        this.bonus = bonus;
        this.notifications = notifications;
        this.audit = audit;
        this.em = em;
        this.clock = clock;
    }

    public static List<Action> actions(ReturnRequest r) {
        return Arrays.stream(Action.values()).filter(a -> ALLOWED.get(a).contains(r.getStatus())
                && (a != Action.REFUND || r.getKind() == ReturnKind.REFUND)
                && (a != Action.REPLACE || r.getKind() == ReturnKind.REPLACEMENT)).toList();
    }

    /** Units of a purchased line still available for a new request (rejected requests free them). */
    public int returnable(Order order, Long productId) {
        int bought = order.getLines().stream().filter(l -> l.getProductId().equals(productId)).mapToInt(OrderLine::getQuantity).sum();
        int requested = requests.findByOrderId(order.getId()).stream()
                .filter(r -> r.getProductId().equals(productId) && r.getStatus() != ReturnStatus.REJECTED)
                .mapToInt(ReturnRequest::getQuantity).sum();
        return Math.max(0, bought - requested);
    }

    public record Draft(Long orderId, Long productId, int quantity, ReturnKind kind, String reason, String description) {
    }

    private ReturnRequest insert(Long actorId, Long userId, Draft d, ReturnStatus status) {
        Order order = d.orderId() == null ? null : orders.findById(d.orderId()).orElse(null);
        need(order != null && order.userId().equals(userId) && order.getStage() == Stage.DELIVERED, "returnEligibility");
        need(d.kind() != null, "invalidReturn");
        need(d.quantity() >= 1 && d.quantity() <= returnable(order, d.productId()), "returnQuantity");
        String reason = d.reason() == null ? "" : d.reason().trim();
        String description = d.description() == null ? "" : d.description().trim();
        need(reason.length() >= 2 && reason.length() <= 200 && description.length() <= 2000, "invalidReturn");
        Instant now = clock.instant();
        ReturnRequest r = new ReturnRequest();
        r.setUserId(userId);
        r.setOrder(order);
        r.setProductId(d.productId());
        r.setQuantity(d.quantity());
        r.setKind(d.kind());
        r.setStatus(status);
        r.setReason(reason);
        r.setDescription(description);
        r.setCreatedBy(actorId);
        r.setCreatedAt(now);
        r.setUpdatedAt(now);
        event(r, status, "", actorId, now);
        return requests.save(r);
    }

    private static void event(ReturnRequest r, ReturnStatus status, String note, Long actorId, Instant now) {
        ReturnEvent e = new ReturnEvent();
        e.setRequest(r);
        e.setStatus(status);
        e.setNote(note);
        e.setActorId(actorId);
        e.setCreatedAt(now);
        r.getEvents().add(e);
    }

    /** Customer: a refund or replacement request for a delivered item of their own order. */
    @Transactional
    public Long request(AuthUser actor, Draft d) {
        need(!actor.admin(), "customerOnly");
        ReturnRequest r = insert(actor.id(), actor.id(), d, ReturnStatus.CREATED);
        notifications.notifyAdmins("newReturn", "#" + r.getId() + " · " + actor.name(),
                NotificationService.route("returnAdmin", r.getId()), "newReturn:" + r.getId());
        return r.getId();
    }

    /** Administrator-initiated request (compensation "replacement" or "refund"), already approved. */
    @Transactional
    public Long createApproved(Long adminId, Long userId, Draft d) {
        ReturnRequest r = insert(adminId, userId, d, ReturnStatus.APPROVED);
        notifications.notify(userId, d.kind() == ReturnKind.REPLACEMENT ? "replacementApproved" : "returnStatus", "#" + r.getId(),
                NotificationService.route("return", r.getId()), "returnStatus:" + r.getId() + ":approved");
        audit.record(adminId, "returnApprove", "return", r.getId(), null, "approved", d.reason());
        return r.getId();
    }

    public record RefundQuote(long lineGoods, long coupon, long bonus, long money, long revenue, long reversal) {
    }

    /** Exact refund of a received request, using the prices and shares frozen in the order. */
    public RefundQuote refundQuote(ReturnRequest r) {
        Order o = r.getOrder();
        OrderLine line = o.getLines().stream().filter(l -> l.getProductId().equals(r.getProductId())).findFirst()
                .orElseThrow(() -> new BusinessException("returnMissing"));
        long lineGoods = line.getUnitPrice() * r.getQuantity();
        List<ReturnRequest> refunded = requests.findByOrderId(o.getId()).stream()
                .filter(x -> x.getStatus() == ReturnStatus.REFUNDED && !x.getId().equals(r.getId())).toList();
        int previousQty = refunded.stream().filter(x -> x.getProductId().equals(r.getProductId())).mapToInt(ReturnRequest::getQuantity).sum();
        long previousPaid = refunded.stream().mapToLong(x -> x.getRefundMoney() == null ? 0 : x.getRefundMoney()).sum();
        long earned = em.createQuery("""
                select coalesce(sum(b.amount), 0) from BonusEntry b where b.orderId = :o and b.reason in ('purchaseBonus', 'campaignBonus')""", Long.class)
                .setParameter("o", o.getId()).getSingleResult();
        long coupon = Money.cumulative(line.getCouponShare(), previousQty + r.getQuantity(), line.getQuantity())
                - Money.cumulative(line.getCouponShare(), previousQty, line.getQuantity());
        long bonusPart = Money.cumulative(line.getBonusShare(), previousQty + r.getQuantity(), line.getQuantity())
                - Money.cumulative(line.getBonusShare(), previousQty, line.getQuantity());
        long paid = o.getGoods() - o.getCouponDiscount() - o.getSpent();
        long money = lineGoods - coupon - bonusPart;
        long reversal = paid > 0 ? Money.cumulative(earned, previousPaid + money, paid) - Money.cumulative(earned, previousPaid, paid) : 0;
        return new RefundQuote(lineGoods, coupon, bonusPart, money, lineGoods - coupon, reversal);
    }

    /** Administrator: moves a request through its life cycle with every side effect in one transaction. */
    @Transactional
    public void process(AuthUser admin, Long id, Action action, String noteText, ItemCondition condition) {
        need(admin.admin(), "adminOnly");
        ReturnRequest r = requests.findById(id).orElseThrow(() -> new BusinessException("returnMissing"));
        need(action != null && ALLOWED.get(action).contains(r.getStatus()), "returnClosed");
        String note = noteText == null ? "" : noteText.trim();
        if (note.length() > 500) note = note.substring(0, 500);
        ReturnStatus before = r.getStatus();
        ReturnStatus status = TARGET.get(action);
        Long orderId = r.getOrder().getId();
        if (action == Action.REJECT) need(note.length() >= 3, "reasonRequired");
        if (action == Action.REFUND) need(r.getKind() == ReturnKind.REFUND, "returnClosed");
        if (action == Action.REPLACE) need(r.getKind() == ReturnKind.REPLACEMENT, "returnClosed");
        if (action == Action.RECEIVE) {
            need(condition != null, "conditionRequired");
            // Only a unit confirmed fit for sale goes back to sellable stock; a faulty one is counted apart.
            boolean sellable = condition == ItemCondition.SELLABLE;
            stock.move(new StockService.Move(r.getProductId(), sellable ? r.getQuantity() : 0, sellable ? 0 : r.getQuantity(),
                    sellable ? MovementKind.RETURN_SELLABLE : MovementKind.RETURN_DEFECTIVE, note, orderId, id, admin.id()));
            r.setItemCondition(condition);
        }
        if (action == Action.REFUND) {
            RefundQuote q = refundQuote(r);
            bonus.credit(r.getUserId(), q.bonus(), "returnedBonus", "return:" + id + ":spent", orderId, -id, false);
            bonus.credit(r.getUserId(), -q.reversal(), "returnReversal", "return:" + id + ":reversal", orderId, id, true);
            r.setRefundMoney(q.money());
            r.setRefundBonus(q.bonus());
            r.setReversedBonus(q.reversal());
            r.setRefundRevenue(q.revenue());
            if (q.bonus() > 0) notifications.notify(r.getUserId(), "returnedBonus", "#" + orderId,
                    NotificationService.route("loyalty", null), "returnedBonus:return:" + id);
            int bought = r.getOrder().getLines().stream().mapToInt(OrderLine::getQuantity).sum();
            int back = requests.findByOrderId(orderId).stream()
                    .filter(x -> x.getStatus() == ReturnStatus.REFUNDED || x.getId().equals(id)).mapToInt(ReturnRequest::getQuantity).sum();
            if (bought - back == 0) r.getOrder().setPayment(Payment.REFUNDED);
        }
        if (action == Action.REPLACE) {
            stock.move(new StockService.Move(r.getProductId(), -r.getQuantity(), 0, MovementKind.REPLACEMENT, note, orderId, id, admin.id()));
        }
        Instant now = clock.instant();
        r.setStatus(status);
        if (!note.isEmpty()) r.setDecision(note);
        r.setUpdatedAt(now);
        event(r, status, note, admin.id(), now);
        String eventName = action == Action.APPROVE && r.getKind() == ReturnKind.REPLACEMENT ? "replacementApproved" : "returnStatus";
        notifications.notify(r.getUserId(), eventName, "#" + id + " · " + status.code(), NotificationService.route("return", id),
                "returnStatus:" + id + ":" + status.code());
        audit.record(admin.id(), "return:" + action.code(), "return", id, before.code(), status.code(), note);
    }

    // ---------------------------------------------------------------- reads

    public record EventView(ReturnStatus status, String note, String at) {
    }

    public record ReturnView(Long id, Long userId, String customer, Long orderId, Long productId, String product, String image,
                             int quantity, ReturnKind kind, ReturnStatus status, String reason, String description, String decision,
                             ItemCondition condition, Long refundMoney, Long refundBonus, Long reversedBonus, String createdAt,
                             String updatedAt, List<Action> actions, List<EventView> events, RefundQuote quote) {
    }

    @Transactional(readOnly = true)
    public List<ReturnView> list(AuthUser actor, ReturnStatus status) {
        List<ReturnRequest> all = actor.admin() ? requests.findAllByOrderByIdDesc() : requests.findByUserIdOrderByIdDesc(actor.id());
        return all.stream().filter(r -> status == null || r.getStatus() == status).map(r -> view(r, false)).toList();
    }

    @Transactional(readOnly = true)
    public ReturnView one(AuthUser actor, Long id) {
        ReturnRequest r = requests.findById(id).orElseThrow(() -> new BusinessException("returnMissing"));
        need(actor.admin() || r.getUserId().equals(actor.id()), "returnMissing");
        return view(r, actor.admin());
    }

    private ReturnView view(ReturnRequest r, boolean withQuote) {
        Product p = products.findById(r.getProductId()).orElse(null);
        String lineName = r.getOrder().getLines().stream().filter(l -> l.getProductId().equals(r.getProductId()))
                .map(OrderLine::getName).findFirst().orElse("");
        String customer = users.findById(r.getUserId()).map(User::getName).orElse("");
        RefundQuote quote = withQuote && r.getKind() == ReturnKind.REFUND
                && EnumSet.of(ReturnStatus.RECEIVED, ReturnStatus.REFUNDED).contains(r.getStatus()) ? refundQuote(r) : null;
        return new ReturnView(r.getId(), r.getUserId(), customer, r.getOrder().getId(), r.getProductId(),
                p == null ? lineName : p.getName(), p == null || p.getImage() == null ? null : "/img/products/" + p.getImage(),
                r.getQuantity(), r.getKind(), r.getStatus(), r.getReason(), r.getDescription(), r.getDecision(), r.getItemCondition(),
                r.getRefundMoney(), r.getRefundBonus(), r.getReversedBonus(), r.getCreatedAt().toString(), r.getUpdatedAt().toString(),
                actions(r), r.getEvents().stream().map(e -> new EventView(e.getStatus(), e.getNote(), e.getCreatedAt().toString())).toList(),
                quote);
    }
}
