package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByUserIdOrderByIdDesc(Long userId);
    List<Order> findAllByOrderByIdDesc();
    Optional<Order> findByIdAndUserId(Long id, Long userId);
    long countByUserIdAndStatusNot(Long userId, OrderStatus status);
    List<Order> findByCreatedAtBetweenOrderById(Instant from, Instant to);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> lock(@Param("id") Long id);
}
