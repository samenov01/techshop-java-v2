package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface OfferUseRepository extends JpaRepository<OfferUse, Long> {
    @Query("select u.offerId, count(u) from OfferUse u, Order o where o.id = u.orderId and o.status <> kz.techshop.domain.OrderStatus.CANCELLED group by u.offerId")
    List<Object[]> liveCounts();

    @Query("select count(u) from OfferUse u, Order o where o.id = u.orderId and u.offerId = :offer and o.user.id = :user and o.status <> kz.techshop.domain.OrderStatus.CANCELLED")
    long liveUsesBy(@Param("offer") Long offerId, @Param("user") Long userId);

    List<OfferUse> findByOrderId(Long orderId);
}
