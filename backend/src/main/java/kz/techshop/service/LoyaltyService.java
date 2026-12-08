package kz.techshop.service;

import kz.techshop.domain.LoyaltyLevel;
import kz.techshop.domain.OrderStatus;
import kz.techshop.domain.ReturnStatus;
import kz.techshop.domain.Stage;
import kz.techshop.repository.LoyaltyLevelRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static kz.techshop.common.BusinessException.need;

/** Loyalty levels: the more a customer has bought, the higher the bonus rate of new orders. */
@Service
public class LoyaltyService {
    private static final Pattern CODE = Pattern.compile("^[a-z0-9_-]{2,20}$");

    private final LoyaltyLevelRepository levels;
    private final SettingsService settings;
    private final NotificationService notifications;
    private final AuditService audit;
    private final EntityManager em;

    public LoyaltyService(LoyaltyLevelRepository levels, SettingsService settings, NotificationService notifications,
                          AuditService audit, EntityManager em) {
        this.levels = levels;
        this.settings = settings;
        this.notifications = notifications;
        this.audit = audit;
        this.em = em;
    }

    public List<LoyaltyLevel> levels() {
        return levels.findAllByOrderByThresholdAsc();
    }

    public boolean enabled() {
        return !"0".equals(settings.get("loyaltyEnabled", "1"));
    }

    /** The standard reward rate is the rate of the base level, so it is kept in one place only. */
    public int baseRate() {
        List<LoyaltyLevel> all = levels();
        return all.isEmpty() ? 3 : all.getFirst().getRate();
    }

    /**
     * Money paid for goods in delivered orders minus refunded money. Delivery fees and amounts
     * paid with bonuses are excluded, so neither shipping nor recycled rewards raise the level.
     */
    public long completedSpend(Long userId) {
        Long paid = em.createQuery("""
                select coalesce(sum(o.goods - o.couponDiscount - o.spent), 0) from Order o
                where o.user.id = :u and o.stage = :stage and o.status = :status""", Long.class)
                .setParameter("u", userId).setParameter("stage", Stage.DELIVERED).setParameter("status", OrderStatus.COMPLETED)
                .getSingleResult();
        Long refunded = em.createQuery("""
                select coalesce(sum(r.refundMoney), 0) from ReturnRequest r where r.userId = :u and r.status = :s""", Long.class)
                .setParameter("u", userId).setParameter("s", ReturnStatus.REFUNDED).getSingleResult();
        return Math.max(0, paid - refunded);
    }

    public record Status(LoyaltyLevel level, LoyaltyLevel next, long spend, boolean enabled, int rate, double progress,
                         long toNext, List<LoyaltyLevel> all) {
    }

    @Transactional(readOnly = true)
    public Status status(Long userId) {
        List<LoyaltyLevel> all = levels();
        long spend = completedSpend(userId);
        boolean on = enabled();
        int index = 0;
        if (on) for (int i = 0; i < all.size(); i++) if (spend >= all.get(i).getThreshold()) index = i;
        LoyaltyLevel level = all.isEmpty() ? null : all.get(index);
        LoyaltyLevel next = on && index + 1 < all.size() ? all.get(index + 1) : null;
        double progress = next == null ? 1 : Math.min(1, (double) (spend - level.getThreshold()) / Math.max(1, next.getThreshold() - level.getThreshold()));
        return new Status(level, next, spend, on, level == null ? 3 : level.getRate(), progress,
                next == null ? 0 : next.getThreshold() - spend, all);
    }

    /** The rate frozen into a new order at checkout. */
    public int earnRate(Long userId) {
        return userId == null ? baseRate() : status(userId).rate();
    }

    /** Notifies once per level when a customer reaches a higher level than ever before. */
    @Transactional
    public void checkLevelUp(Long userId) {
        Status s = status(userId);
        if (!s.enabled() || s.level() == null) return;
        int index = s.all().indexOf(s.level());
        String key = "levelReached:" + userId;
        if (index > settings.number(key, 0)) {
            notifications.notify(userId, "levelUp", s.level().getCode(), NotificationService.route("loyalty", null),
                    "levelUp:" + userId + ":" + s.level().getCode());
            settings.set(key, String.valueOf(index));
        }
    }

    public record LevelDraft(String code, String nameRu, String nameKk, String nameEn, long threshold, int rate) {
    }

    @Transactional
    public void save(Long adminId, List<LevelDraft> drafts, boolean enable) {
        need(drafts != null && !drafts.isEmpty() && drafts.size() <= 8, "invalidLevels");
        need(drafts.getFirst().threshold() == 0, "invalidLevels");
        for (int i = 0; i < drafts.size(); i++) {
            LevelDraft l = drafts.get(i);
            need(l.code() != null && CODE.matcher(l.code()).matches()
                    && List.of(n(l.nameRu()), n(l.nameKk()), n(l.nameEn())).stream().allMatch(v -> !v.isEmpty() && v.length() <= 30), "invalidLevels");
            need(l.threshold() >= 0 && l.threshold() <= 100_000_000_000L, "invalidLevels");
            need(l.rate() >= 0 && l.rate() <= 100, "invalidLevels");
            if (i > 0) need(l.threshold() > drafts.get(i - 1).threshold(), "invalidLevels");
        }
        need(new HashSet<>(drafts.stream().map(LevelDraft::code).toList()).size() == drafts.size(), "invalidLevels");
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("enabled", enabled());
        before.put("levels", levels().stream().map(l -> l.getCode() + ":" + l.getThreshold() + ":" + l.getRate()).toList());
        levels.deleteAllInBatch();
        for (LevelDraft d : drafts) {
            LoyaltyLevel l = new LoyaltyLevel();
            l.setCode(d.code());
            l.setNameRu(d.nameRu().trim());
            l.setNameKk(d.nameKk().trim());
            l.setNameEn(d.nameEn().trim());
            l.setThreshold(d.threshold());
            l.setRate(d.rate());
            levels.save(l);
        }
        settings.set("loyaltyEnabled", enable ? "1" : "0");
        audit.record(adminId, "loyaltyRules", "loyalty", null, before, Map.of("enabled", enable, "levels", drafts), "");
    }

    private static String n(String s) {
        return s == null ? "" : s.trim();
    }
}
