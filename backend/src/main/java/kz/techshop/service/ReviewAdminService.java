package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.common.Shop;
import kz.techshop.domain.*;
import kz.techshop.repository.*;
import kz.techshop.security.AuthUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

import static kz.techshop.common.BusinessException.need;

/** Administrator view of reviews with the purchase behind each one, and the official replies. */
@Service
public class ReviewAdminService {
    private final ReviewRepository reviews;
    private final ReviewReplyRepository replies;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final BonusEntryRepository bonusEntries;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public ReviewAdminService(ReviewRepository reviews, ReviewReplyRepository replies, ProductRepository products, OrderRepository orders,
                              BonusEntryRepository bonusEntries, NotificationService notifications, AuditService audit, Clock clock) {
        this.reviews = reviews;
        this.replies = replies;
        this.products = products;
        this.orders = orders;
        this.bonusEntries = bonusEntries;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    public record AdminReview(Long id, Long productId, String product, String author, int rating, String body, String createdAt,
                              Long orderId, Long customerId, String customer, Long purchase, String code, long reward,
                              String reply, String replyAt, String replyUpdated) {
    }

    public record Filter(String reply, String tone, LocalDate from, LocalDate to, Long productId, Integer rating, String sort) {
    }

    @Transactional(readOnly = true)
    public List<AdminReview> list(Filter f) {
        Comparator<AdminReview> order = switch (f.sort() == null ? "newest" : f.sort()) {
            case "oldest" -> Comparator.comparing(AdminReview::id);
            case "ratingLow" -> Comparator.comparingInt(AdminReview::rating).thenComparing(AdminReview::id, Comparator.reverseOrder());
            case "ratingHigh" -> Comparator.comparingInt(AdminReview::rating).reversed().thenComparing(AdminReview::id, Comparator.reverseOrder());
            default -> Comparator.comparing(AdminReview::id).reversed();
        };
        return reviews.findAllByOrderByIdDesc().stream()
                .filter(r -> f.from() == null || !Shop.day(r.getCreatedAt()).isBefore(f.from()))
                .filter(r -> f.to() == null || !Shop.day(r.getCreatedAt()).isAfter(f.to()))
                .filter(r -> f.productId() == null || f.productId().equals(r.getProductId()))
                .filter(r -> f.rating() == null || f.rating() == r.getRating())
                .filter(r -> !"positive".equals(f.tone()) || r.getRating() >= 4)
                .filter(r -> !"negative".equals(f.tone()) || r.getRating() <= 2)
                .map(this::view)
                .filter(v -> !"unanswered".equals(f.reply()) || v.reply() == null)
                .filter(v -> !"answered".equals(f.reply()) || v.reply() != null)
                .sorted(order).toList();
    }

    private AdminReview view(Review r) {
        String product = products.findById(r.getProductId()).map(Product::getName).orElse("");
        Order order = r.getOrderId() == null ? null : orders.findById(r.getOrderId()).orElse(null);
        Long purchase = order == null ? null : order.getLines().stream().filter(l -> l.getProductId().equals(r.getProductId()))
                .mapToLong(OrderLine::amount).sum();
        long reward = order == null ? 0 : bonusEntries.findByOrderId(order.getId()).stream()
                .filter(b -> "reviewReward".equals(b.getReason()) && b.getRef() == r.getProductId()).mapToLong(BonusEntry::getAmount).sum();
        ReviewReply reply = replies.findById(r.getId()).orElse(null);
        return new AdminReview(r.getId(), r.getProductId(), product, r.getAuthor(), r.getRating(), r.getBody(), r.getCreatedAt().toString(),
                r.getOrderId(), order == null ? null : order.userId(), order == null ? null : order.getBuyer(), purchase,
                order == null || order.getCouponCode().isEmpty() ? null : order.getCouponCode(), reward,
                reply == null ? null : reply.getBody(), reply == null ? null : reply.getCreatedAt().toString(),
                reply == null ? null : reply.getUpdatedAt().toString());
    }

    /** Publishes or edits the official reply; the review itself is never changed. */
    @Transactional
    public void saveReply(AuthUser admin, Long reviewId, String text) {
        need(admin.admin(), "adminOnly");
        String body = text == null ? "" : text.trim();
        need(body.length() >= 2 && body.length() <= 2000, "invalidReply");
        Review review = reviews.findById(reviewId).orElseThrow(() -> new BusinessException("reviewMissing"));
        Instant now = clock.instant();
        ReviewReply existing = replies.findById(reviewId).orElse(null);
        if (existing != null) {
            String before = existing.getBody();
            existing.setBody(body);
            existing.setUpdatedAt(now);
            existing.setAdminId(admin.id());
            audit.record(admin.id(), "reviewReplyEdit", "review", reviewId, before, body, "");
            return;
        }
        ReviewReply reply = new ReviewReply();
        reply.setReviewId(reviewId);
        reply.setAdminId(admin.id());
        reply.setBody(body);
        reply.setCreatedAt(now);
        reply.setUpdatedAt(now);
        replies.save(reply);
        audit.record(admin.id(), "reviewReply", "review", reviewId, null, body, "");
        if (review.getUserId() != null) {
            notifications.notify(review.getUserId(), "reviewReply", "#" + reviewId, NotificationService.route("product", review.getProductId()),
                    "reviewReply:" + reviewId);
        }
    }

    @Transactional
    public void deleteReply(AuthUser admin, Long reviewId) {
        need(admin.admin(), "adminOnly");
        ReviewReply existing = replies.findById(reviewId).orElseThrow(() -> new BusinessException("reviewMissing"));
        replies.delete(existing);
        audit.record(admin.id(), "reviewReplyDelete", "review", reviewId, existing.getBody(), null, "");
    }
}
