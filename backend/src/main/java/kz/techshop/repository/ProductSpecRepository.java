package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface ProductSpecRepository extends JpaRepository<ProductSpec, Long> {
    @Query("select s from ProductSpec s join fetch s.product order by s.product.id, s.sortOrder")
    List<ProductSpec> findAllWithProduct();
}
