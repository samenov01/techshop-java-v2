package kz.techshop.repository;

import kz.techshop.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;

public interface TicketMessageRepository extends JpaRepository<TicketMessage, Long> {
    @Query("select count(m) from TicketMessage m where m.ticket.user.id = :user and m.authorRole = kz.techshop.domain.Role.ADMIN and m.readAt is null")
    long unreadForCustomer(@Param("user") Long userId);

    @Query("select count(m) from TicketMessage m where m.authorRole = kz.techshop.domain.Role.CUSTOMER and m.readAt is null")
    long unreadForAdmins();
}
