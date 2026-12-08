package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface BonusEntryRepository extends JpaRepository<BonusEntry, Long> {
    @Query("select coalesce(sum(b.amount), 0) from BonusEntry b where b.userId = :user")
    long balance(@Param("user") Long userId);

    boolean existsBySourceKey(String sourceKey);
    List<BonusEntry> findByUserIdOrderByIdDesc(Long userId);
    List<BonusEntry> findByOrderId(Long orderId);
}
