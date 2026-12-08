package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface PriceChangeRepository extends JpaRepository<PriceChange, Long> {
    List<PriceChange> findByProductIdOrderByIdDesc(Long productId);
}
