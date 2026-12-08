package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    List<Review> findByProductIdOrderByIdDesc(Long productId);
    List<Review> findAllByOrderByIdDesc();
    boolean existsByOrderIdAndProductId(Long orderId, Long productId);
    List<Review> findByOrderId(Long orderId);

    @Query("select r.productId, avg(r.rating), count(r) from Review r group by r.productId")
    List<Object[]> ratingSummary();
}
