package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface ProductComparisonRepository extends JpaRepository<ProductComparison, Long> {
    List<ProductComparison> findByOwnerKeyOrderByAddedAtAscIdAsc(String ownerKey);
    Optional<ProductComparison> findByOwnerKeyAndProductId(String ownerKey, Long productId);
    void deleteByOwnerKey(String ownerKey);
}
