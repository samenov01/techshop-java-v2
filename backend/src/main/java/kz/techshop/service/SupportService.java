package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.*;

import static kz.techshop.common.BusinessException.need;

/** Support chat between customers and the shop. A customer sees only their own conversations. */
@Service
public class SupportService {
    private final TicketRepository tickets;
    private final TicketMessageRepository messages;
    private final OrderRepository orders;
    private final AccountService accounts;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public SupportService(TicketRepository tickets, TicketMessageRepository messages, OrderRepository orders, AccountService accounts,
                          NotificationService notifications, AuditService audit, Clock clock) {
        this.tickets = tickets;
        this.messages = messages;
        this.orders = orders;
        this.accounts = accounts;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    /** Opens a conversation; the first message starts the thread. */
    @Transactional
    public Long open(AuthUser actor, String text, Long orderId, TicketTopic topic) {
        need(!actor.admin(), "customerOnly");
        String body = text == null ? "" : text.trim();
        need(body.length() >= 3 && body.length() <= 2000, "invalidMessage");
        if (orderId != null) need(orders.findByIdAndUserId(orderId, actor.id()).isPresent(), "orderMissing");
        Instant now = clock.instant();
        Ticket t = new Ticket();
        t.setUser(accounts.user(actor.id()));
        t.setOrderId(orderId);
        t.setTopic(topic == null ? TicketTopic.OTHER : topic);
        t.setStatus(TicketStatus.NEW);
        t.setPriority(TicketPriority.NORMAL);
        t.setCreatedAt(now);
        t.setUpdatedAt(now);
        addMessage(t, actor, body, now);
        tickets.save(t);
        notifications.notifyAdmins("newTicket", "#" + t.getId() + " · " + actor.name(), NotificationService.route("ticket", t.getId()),
                "newTicket:" + t.getId());
        return t.getId();
    }

    private static TicketMessage addMessage(Ticket t, AuthUser actor, String body, Instant now) {
        TicketMessage m = new TicketMessage();
        m.setTicket(t);
        m.setAuthorId(actor.id());
        m.setAuthorRole(actor.role());
        m.setBody(body);
        m.setCreatedAt(now);
        t.getMessages().add(m);
        return m;
    }

    private Ticket owned(AuthUser actor, Long id) {
        Ticket t = tickets.findById(id).orElseThrow(() -> new BusinessException("ticketMissing"));
        need(actor.admin() || t.getUser().getId().equals(actor.id()), "ticketMissing");
        return t;
    }

    /**
     * Adds a message. An administrator reply waits for the customer; a customer reply to a waiting
     * or resolved conversation puts it back in progress.
     */
    @Transactional
    public void send(AuthUser actor, Long id, String text) {
        Ticket t = owned(actor, id);
        String body = text == null ? "" : text.trim();
        need(!body.isEmpty() && body.length() <= 2000, "invalidMessage");
        need(t.getStatus() != TicketStatus.CLOSED || actor.admin(), "ticketClosed");
        Instant now = clock.instant();
        TicketMessage m = addMessage(t, actor, body, now);
        tickets.saveAndFlush(t);
        if (actor.admin()) {
            if (t.getStatus() == TicketStatus.NEW || t.getStatus() == TicketStatus.IN_PROGRESS) t.setStatus(TicketStatus.AWAITING_CUSTOMER);
            notifications.notify(t.getUser().getId(), "supportMessage", "#" + id, NotificationService.route("ticket", id), "supportMessage:" + m.getId());
            audit.record(actor.id(), "supportReply", "ticket", id, null, body.length() > 200 ? body.substring(0, 200) : body, "");
        } else {
            if (t.getStatus() == TicketStatus.AWAITING_CUSTOMER || t.getStatus() == TicketStatus.RESOLVED) t.setStatus(TicketStatus.IN_PROGRESS);
            notifications.notifyAdmins("ticketMessage", "#" + id + " · " + t.getUser().getName(), NotificationService.route("ticket", id),
                    "ticketMessage:" + m.getId());
        }
        t.setUpdatedAt(now);
    }

    /** Administrator: status (including closing and reopening) and priority. */
    @Transactional
    public void update(AuthUser admin, Long id, TicketStatus status, TicketPriority priority) {
        need(admin.admin(), "adminOnly");
        Ticket t = owned(admin, id);
        Instant now = clock.instant();
        if (status != null && status != t.getStatus()) {
            TicketStatus before = t.getStatus();
            t.setStatus(status);
            t.setUpdatedAt(now);
            notifications.notify(t.getUser().getId(), "ticketStatus", "#" + id + " · " + status.code(), NotificationService.route("ticket", id),
                    "ticketStatus:" + id + ":" + status.code() + ":" + now.toEpochMilli());
            audit.record(admin.id(), "ticketStatus", "ticket", id, before.code(), status.code(), "");
        }
        if (priority != null && priority != t.getPriority()) {
            TicketPriority before = t.getPriority();
            t.setPriority(priority);
            t.setUpdatedAt(now);
            audit.record(admin.id(), "ticketPriority", "ticket", id, before.code(), priority.code(), "");
        }
    }

    public record MessageView(Long id, Long authorId, Role authorRole, String body, String at, boolean read) {
    }

    public record TicketView(Long id, Long userId, String customer, Long orderId, TicketTopic topic, TicketStatus status,
                             TicketPriority priority, String createdAt, String updatedAt, long unread, String last,
                             List<MessageView> messages) {
    }

    private TicketView view(Ticket t, AuthUser viewer, boolean withMessages) {
        List<TicketMessage> all = t.getMessages();
        long unread = all.stream().filter(m -> m.getReadAt() == null && m.getAuthorRole() != viewer.role()).count();
        return new TicketView(t.getId(), t.getUser().getId(), t.getUser().getName(), t.getOrderId(), t.getTopic(), t.getStatus(),
                t.getPriority(), t.getCreatedAt().toString(), t.getUpdatedAt().toString(), unread,
                all.isEmpty() ? "" : all.getLast().getBody(),
                withMessages ? all.stream().map(m -> new MessageView(m.getId(), m.getAuthorId(), m.getAuthorRole(), m.getBody(),
                        m.getCreatedAt().toString(), m.getReadAt() != null)).toList() : List.of());
    }

    private static int urgency(TicketPriority p) {
        return p == TicketPriority.URGENT ? 0 : p == TicketPriority.HIGH ? 1 : 2;
    }

    /** status "open" means everything not resolved or closed. */
    @Transactional(readOnly = true)
    public List<TicketView> list(AuthUser actor, String status, TicketTopic topic, Long userId) {
        List<Ticket> all = actor.admin() ? tickets.findAllByOrderByUpdatedAtDescIdDesc() : tickets.findByUserIdOrderByUpdatedAtDescIdDesc(actor.id());
        TicketStatus exact = status == null || status.isBlank() || "open".equals(status) ? null : kz.techshop.common.Codes.parse(TicketStatus.class, status);
        return all.stream()
                .filter(t -> !actor.admin() || userId == null || t.getUser().getId().equals(userId))
                .filter(t -> !"open".equals(status) || (t.getStatus() != TicketStatus.RESOLVED && t.getStatus() != TicketStatus.CLOSED))
                .filter(t -> exact == null || t.getStatus() == exact)
                .filter(t -> topic == null || t.getTopic() == topic)
                .sorted(Comparator.comparingInt((Ticket t) -> urgency(t.getPriority())))
                .map(t -> view(t, actor, false)).toList();
    }

    /** Opening a conversation marks the other side's messages as read for this viewer. */
    @Transactional
    public TicketView open(AuthUser actor, Long id) {
        Ticket t = owned(actor, id);
        Instant now = clock.instant();
        t.getMessages().stream().filter(m -> m.getReadAt() == null && m.getAuthorRole() != actor.role()).forEach(m -> m.setReadAt(now));
        return view(t, actor, true);
    }

    public record Counters(long unread, long fresh, long open) {
    }

    @Transactional(readOnly = true)
    public Counters counters(AuthUser actor) {
        List<Ticket> all = actor.admin() ? tickets.findAll() : tickets.findByUserIdOrderByUpdatedAtDescIdDesc(actor.id());
        long unread = all.stream().flatMap(t -> t.getMessages().stream()).filter(m -> m.getReadAt() == null && m.getAuthorRole() != actor.role()).count();
        long fresh = all.stream().filter(t -> t.getStatus() == TicketStatus.NEW).count();
        long open = all.stream().filter(t -> t.getStatus() != TicketStatus.RESOLVED && t.getStatus() != TicketStatus.CLOSED).count();
        return new Counters(unread, fresh, open);
    }
}
