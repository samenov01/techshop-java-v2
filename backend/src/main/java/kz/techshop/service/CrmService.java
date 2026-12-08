package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.*;

import static kz.techshop.common.BusinessException.need;

/** Customer relationship management and the audit journal. Password hashes are never returned. */
@Service
public class CrmService {
    private final UserRepository users;
    private final OrderRepository orders;
    private final ReviewRepository reviews;
    private final ReviewReplyRepository replies;
    private final TicketRepository tickets;
    private final CompensationRepository compensations;
    private final ReturnRequestRepository returns;
    private final FavoriteRepository favorites;
    private final ProductRepository products;
    private final CustomerNoteRepository notes;
    private final AdminLogRepository logs;
    private final BonusService bonus;
    private final LoyaltyService loyalty;
    private final AuditService audit;
    private final Clock clock;

    public CrmService(UserRepository users, OrderRepository orders, ReviewRepository reviews, ReviewReplyRepository replies,
                      TicketRepository tickets, CompensationRepository compensations, ReturnRequestRepository returns,
                      FavoriteRepository favorites, ProductRepository products, CustomerNoteRepository notes, AdminLogRepository logs,
                      BonusService bonus, LoyaltyService loyalty, AuditService audit, Clock clock) {
        this.users = users;
        this.orders = orders;
        this.reviews = reviews;
        this.replies = replies;
        this.tickets = tickets;
        this.compensations = compensations;
        this.returns = returns;
        this.favorites = favorites;
        this.products = products;
        this.notes = notes;
        this.logs = logs;
        this.bonus = bonus;
        this.loyalty = loyalty;
        this.audit = audit;
        this.clock = clock;
    }

    public record Customer(Long id, String name, String email, String phone, String createdAt, long orders, long completed,
                           long spent, long average, long balance, String level, int levelIndex) {
    }

    @Transactional(readOnly = true)
    public List<Customer> customers(String query, String sort) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String digits = q.replaceAll("\\D", "");
        List<Customer> list = users.findByRole(Role.CUSTOMER).stream()
                .filter(u -> q.isEmpty() || u.getName().toLowerCase(Locale.ROOT).contains(q) || u.getEmail().contains(q)
                        || (!digits.isEmpty() && u.getPhone().replaceAll("\\D", "").contains(digits)))
                .map(this::customer).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        Comparator<Customer> by = switch (sort == null ? "spent" : sort) {
            case "orders" -> Comparator.comparingLong(Customer::orders).reversed();
            case "level" -> Comparator.comparingInt(Customer::levelIndex).reversed().thenComparing(Comparator.comparingLong(Customer::spent).reversed());
            case "registered" -> Comparator.comparing(Customer::createdAt).reversed();
            case "name" -> Comparator.comparing(Customer::name, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparingLong(Customer::spent).reversed();
        };
        list.sort(by);
        return list;
    }

    private Customer customer(User u) {
        List<Order> own = orders.findByUserIdOrderByIdDesc(u.getId());
        List<Order> done = own.stream().filter(o -> o.getStage() == Stage.DELIVERED).toList();
        long spent = done.stream().mapToLong(o -> o.getTotal() - o.getFee()).sum();
        LoyaltyService.Status s = loyalty.status(u.getId());
        return new Customer(u.getId(), u.getName(), u.getEmail(), u.getPhone(), u.getCreatedAt().toString(), own.size(), done.size(), spent,
                done.isEmpty() ? 0 : Math.round((double) spent / done.size()), bonus.balance(u.getId()),
                s.level() == null ? "" : s.level().getCode(), s.level() == null ? 0 : s.all().indexOf(s.level()));
    }

    public record Card(Customer customer, List<Map<String, Object>> orders, List<Map<String, Object>> reviews,
                       List<Map<String, Object>> tickets, List<Map<String, Object>> compensations, List<Map<String, Object>> returns,
                       List<Map<String, Object>> favorites, List<Map<String, Object>> notes, List<BonusService.EntryView> bonus) {
    }

    @Transactional(readOnly = true)
    public Card card(Long userId) {
        User u = users.findById(userId).filter(x -> x.getRole() == Role.CUSTOMER).orElseThrow(() -> new BusinessException("customerMissing"));
        Map<Long, String> names = new HashMap<>();
        products.findAll().forEach(p -> names.put(p.getId(), p.getName()));
        Map<Long, String> admins = new HashMap<>();
        users.findByRole(Role.ADMIN).forEach(a -> admins.put(a.getId(), a.getName()));
        List<Map<String, Object>> orderRows = orders.findByUserIdOrderByIdDesc(userId).stream()
                .map(o -> row("id", o.getId(), "createdAt", o.getCreatedAt().toString(), "total", o.getTotal(), "stage", o.getStage().code(),
                        "code", o.getCouponCode())).toList();
        List<Map<String, Object>> reviewRows = reviews.findAllByOrderByIdDesc().stream().filter(r -> userId.equals(r.getUserId()))
                .map(r -> row("id", r.getId(), "product", names.getOrDefault(r.getProductId(), ""), "rating", r.getRating(), "body", r.getBody(),
                        "createdAt", r.getCreatedAt().toString(), "reply", replies.findById(r.getId()).map(ReviewReply::getBody).orElse(null))).toList();
        List<Map<String, Object>> ticketRows = tickets.findByUserIdOrderByUpdatedAtDescIdDesc(userId).stream()
                .map(t -> row("id", t.getId(), "topic", t.getTopic().code(), "status", t.getStatus().code(), "updatedAt", t.getUpdatedAt().toString())).toList();
        List<Map<String, Object>> compRows = compensations.findByUserIdOrderByIdDesc(userId).stream()
                .map(c -> row("id", c.getId(), "kind", c.getKind().code(), "amount", c.getAmount(), "reason", c.getReason(), "createdAt", c.getCreatedAt().toString())).toList();
        List<Map<String, Object>> returnRows = returns.findByUserIdOrderByIdDesc(userId).stream()
                .map(r -> row("id", r.getId(), "orderId", r.getOrder().getId(), "kind", r.getKind().code(), "status", r.getStatus().code(),
                        "createdAt", r.getCreatedAt().toString())).toList();
        List<Map<String, Object>> favRows = favorites.findByOwnerKeyOrderByIdDesc("u:" + userId).stream()
                .map(f -> row("id", f.getProductId(), "name", names.getOrDefault(f.getProductId(), ""))).toList();
        List<Map<String, Object>> noteRows = notes.findByUserIdOrderByIdDesc(userId).stream()
                .map(n -> row("id", n.getId(), "body", n.getBody(), "at", n.getCreatedAt().toString(), "admin", admins.getOrDefault(n.getAdminId(), ""))).toList();
        List<BonusService.EntryView> entries = bonus.history(userId);
        return new Card(customer(u), orderRows, reviewRows, ticketRows, compRows, returnRows, favRows, noteRows,
                entries.size() > 50 ? entries.subList(0, 50) : entries);
    }

    private static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    /** Internal note visible to administrators only. */
    @Transactional
    public void addNote(AuthUser admin, Long userId, String text) {
        String body = text == null ? "" : text.trim();
        need(!body.isEmpty() && body.length() <= 2000, "invalidMessage");
        need(users.findById(userId).filter(u -> u.getRole() == Role.CUSTOMER).isPresent(), "customerMissing");
        CustomerNote n = new CustomerNote();
        n.setUserId(userId);
        n.setAdminId(admin.id());
        n.setBody(body);
        n.setCreatedAt(clock.instant());
        notes.save(n);
        audit.record(admin.id(), "customerNote", "user", userId, null, body.length() > 100 ? body.substring(0, 100) : body, "");
    }

    public record AuditRow(Long id, String admin, String action, String entity, Long entityId, String oldValue, String newValue,
                           String reason, String at) {
    }

    /** Read-only journal of administrator actions. */
    @Transactional(readOnly = true)
    public List<AuditRow> auditLog(String action, String entity, String query) {
        Map<Long, String> admins = new HashMap<>();
        users.findByRole(Role.ADMIN).forEach(a -> admins.put(a.getId(), a.getName()));
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return logs.findTop300ByOrderByIdDesc().stream()
                .filter(l -> action == null || action.isBlank() || l.getAction().startsWith(action))
                .filter(l -> entity == null || entity.isBlank() || l.getEntity().equals(entity))
                .filter(l -> q.isEmpty() || contains(l.getOldValue(), q) || contains(l.getNewValue(), q) || contains(l.getReason(), q))
                .map(l -> new AuditRow(l.getId(), admins.getOrDefault(l.getAdminId(), "#" + l.getAdminId()), l.getAction(), l.getEntity(),
                        l.getEntityId(), l.getOldValue(), l.getNewValue(), l.getReason(), l.getCreatedAt().toString())).toList();
    }

    private static boolean contains(String s, String q) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(q);
    }
}
