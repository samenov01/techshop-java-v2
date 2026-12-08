package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface CampaignSeenRepository extends JpaRepository<CampaignSeen, Long> {
    boolean existsByUserIdAndOfferId(Long userId, Long offerId);
}
