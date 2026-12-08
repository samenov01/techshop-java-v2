package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface CompensationRepository extends JpaRepository<Compensation, Long> {
    boolean existsByRequestKey(String requestKey);
    List<Compensation> findAllByOrderByIdDesc();
    List<Compensation> findByUserIdOrderByIdDesc(Long userId);

    @Query("select count(c) > 0 from Compensation c where c.userId = :user and c.kind = :kind and c.status = 'GRANTED' and ((:order is null and c.orderId is null) or c.orderId = :order) and ((:ticket is null and c.ticketId is null) or c.ticketId = :ticket)")
    boolean duplicate(@Param("user") Long userId, @Param("kind") CompensationKind kind, @Param("order") Long orderId, @Param("ticket") Long ticketId);
}
