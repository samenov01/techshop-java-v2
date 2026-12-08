package kz.techshop.service;

import kz.techshop.common.BusinessException;
import kz.techshop.domain.MovementKind;
import kz.techshop.domain.Product;
import kz.techshop.domain.StockMovement;
import kz.techshop.domain.StockSubscription;
import kz.techshop.repository.ProductRepository;
import kz.techshop.repository.StockMovementRepository;
import kz.techshop.repository.StockSubscriptionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * The only place where product stock changes. Each change locks the product row
 * (SELECT ... FOR UPDATE), refuses to go below zero and is written to the warehouse journal.
 */
@Service
public class StockService {
    private final ProductRepository products;
    private final StockMovementRepository movements;
    private final StockSubscriptionRepository subscriptions;
    private final NotificationService notifications;
    private final Clock clock;
    private final EntityManager em;

    public StockService(ProductRepository products, StockMovementRepository movements, StockSubscriptionRepository subscriptions,
                        NotificationService notifications, Clock clock, EntityManager em) {
        this.em = em;
        this.products = products;
        this.movements = movements;
        this.subscriptions = subscriptions;
        this.notifications = notifications;
        this.clock = clock;
    }

    public record Move(Long productId, int delta, int defectiveDelta, MovementKind kind, String reason,
                       Long orderId, Long returnId, Long actorId) {
        public static Move of(Long productId, int delta, MovementKind kind, Long orderId, Long actorId) {
            return new Move(productId, delta, 0, kind, "", orderId, null, actorId);
        }
    }

    /**
     * Locks the product rows with SELECT ... FOR UPDATE and reloads their current state. Rows are
     * locked in id order, so two checkouts never wait for each other in opposite order (no deadlock).
     * A concurrent checkout of the same product waits here until this transaction commits.
     */
    @Transactional
    public List<Product> lock(Collection<Long> ids) {
        em.flush();
        return ids.stream().distinct().sorted().map(this::lockOne).toList();
    }

    private Product lockOne(Long id) {
        Product product = em.find(Product.class, id);
        if (product == null) throw new BusinessException("unavailable");
        em.refresh(product, LockModeType.PESSIMISTIC_WRITE);
        return product;
    }

    @Transactional
    public StockMovement move(Move move) {
        Product product = lock(List.of(move.productId())).getFirst();
        int before = product.getStock();
        int after = before + move.delta();
        int defectiveAfter = product.getDefective() + move.defectiveDelta();
        if (after < 0 || defectiveAfter < 0) throw new BusinessException("stock");
        product.setStock(after);
        product.setDefective(defectiveAfter);

        StockMovement m = new StockMovement();
        m.setProductId(product.getId());
        m.setDelta(move.delta());
        m.setDefectiveDelta(move.defectiveDelta());
        m.setKind(move.kind());
        String reason = move.reason() == null ? "" : move.reason().trim();
        m.setReason(reason.length() > 300 ? reason.substring(0, 300) : reason);
        m.setStockAfter(after);
        m.setDefectiveAfter(defectiveAfter);
        m.setOrderId(move.orderId());
        m.setReturnId(move.returnId());
        m.setActorId(move.actorId());
        m.setCreatedAt(clock.instant());
        movements.save(m);
        afterChange(product, before, after, m.getId());
        return m;
    }

    /** Back-in-stock alerts for subscribers; low and no stock alerts for administrators. */
    private void afterChange(Product product, int before, int after, Long movement) {
        Long id = product.getId();
        if (before == 0 && after > 0) {
            for (StockSubscription s : subscriptions.findByProductId(id)) {
                notifications.notify(s.getUserId(), "backInStock", product.getName(),
                        NotificationService.route("product", id), "backInStock:" + id + ":" + movement);
            }
            subscriptions.deleteByProductId(id);
        }
        Map<String, Object> warehouse = NotificationService.route("warehouse", id);
        if (after == 0 && before > 0) {
            notifications.notifyAdmins("outOfStock", product.getName(), warehouse, "outOfStock:" + id + ":" + movement);
        } else if (after > 0 && after <= product.getMinStock() && before > product.getMinStock()) {
            notifications.notifyAdmins("lowStock", product.getName() + " · " + after, warehouse, "lowStock:" + id + ":" + movement);
        }
    }
}
