package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface AddressRepository extends JpaRepository<Address, Long> {
    List<Address> findByUserIdOrderByMainDescIdAsc(Long userId);
    Optional<Address> findByIdAndUserId(Long id, Long userId);
}
