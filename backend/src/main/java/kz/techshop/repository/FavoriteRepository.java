package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {
    List<Favorite> findByOwnerKeyOrderByIdDesc(String ownerKey);
    Optional<Favorite> findByOwnerKeyAndProductId(String ownerKey, Long productId);
    List<Favorite> findByProductId(Long productId);
}
