package kz.techshop.service;

import kz.techshop.domain.Notification;
import kz.techshop.repository.NotificationRepository;
import kz.techshop.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.List;
import java.util.Map;

/**
 * In-app notifications written inside the business transactions of other services.
 * With a dedupe key the same event is recorded at most once per user.
 */
@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final JsonMapper json;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, UserRepository users, JsonMapper json, Clock clock) {
        this.notifications = notifications;
        this.users = users;
        this.json = json;
        this.clock = clock;
    }

    /** route says which screen the notification opens, for example {page: "order", id: 5}. */
    @Transactional
    public void notify(Long userId, String event, String detail, Map<String, Object> route, String dedupe) {
        if (dedupe != null && notifications.existsByUserIdAndDedupe(userId, dedupe)) return;
        Notification n = new Notification();
        n.setUserId(userId);
        n.setEvent(event);
        n.setDetail(detail.length() > 200 ? detail.substring(0, 200) : detail);
        n.setCreatedAt(clock.instant());
        n.setRoute(route == null ? "" : json.writeValueAsString(route));
        n.setDedupe(dedupe);
        notifications.save(n);
    }

    public void notify(Long userId, String event, String detail, Map<String, Object> route) {
        notify(userId, event, detail, route, null);
    }

    @Transactional
    public void notifyAdmins(String event, String detail, Map<String, Object> route, String dedupe) {
        for (Long id : users.adminIds()) notify(id, event, detail, route, dedupe);
    }

    public static Map<String, Object> route(String page, Object id) {
        return id == null ? Map.of("page", page) : Map.of("page", page, "id", id);
    }

    public record NotificationView(Long id, String event, String detail, String createdAt, boolean read, String route) {
    }

    @Transactional(readOnly = true)
    public List<NotificationView> list(Long userId) {
        return notifications.findTop100ByUserIdOrderByIdDesc(userId).stream()
                .map(n -> new NotificationView(n.getId(), n.getEvent(), n.getDetail(), n.getCreatedAt().toString(),
                        n.getReadAt() != null, n.getRoute()))
                .toList();
    }

    @Transactional(readOnly = true)
    public long unread(Long userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public void markRead(Long userId, Long id) {
        if (id == null) {
            notifications.markAllRead(userId, clock.instant());
            return;
        }
        notifications.findById(id).filter(n -> n.getUserId().equals(userId) && n.getReadAt() == null)
                .ifPresent(n -> n.setReadAt(clock.instant()));
    }
}
