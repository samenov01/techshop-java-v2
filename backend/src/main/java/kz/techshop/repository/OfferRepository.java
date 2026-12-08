package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface OfferRepository extends JpaRepository<Offer, Long> {
    Optional<Offer> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
    List<Offer> findAllByOrderByIdDesc();
    List<Offer> findByUserIdOrderByIdDesc(Long userId);
}
