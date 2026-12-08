package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface StockSubscriptionRepository extends JpaRepository<StockSubscription, Long> {
    List<StockSubscription> findByProductId(Long productId);
    List<StockSubscription> findByUserId(Long userId);
    Optional<StockSubscription> findByUserIdAndProductId(Long userId, Long productId);
    void deleteByProductId(Long productId);
}
