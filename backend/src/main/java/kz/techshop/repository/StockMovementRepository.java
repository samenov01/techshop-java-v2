package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    List<StockMovement> findTop200ByOrderByIdDesc();
    List<StockMovement> findTop200ByProductIdOrderByIdDesc(Long productId);
    List<StockMovement> findByOrderId(Long orderId);
}
