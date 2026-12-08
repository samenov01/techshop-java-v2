package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
    List<CartItem> findByOwnerKeyOrderById(String ownerKey);
    Optional<CartItem> findByOwnerKeyAndProductId(String ownerKey, Long productId);
    void deleteByOwnerKey(String ownerKey);
}
