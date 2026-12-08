package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Goodwill compensation granted by an administrator. requestKey makes the grant idempotent. */
@Entity
@Table(name = "compensations")
@Getter @Setter @NoArgsConstructor
public class Compensation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    private Long adminId;
    @Column(name = "order_id")
    private Long orderId;
    private Long ticketId;
    @Enumerated(EnumType.STRING)
    private CompensationKind kind;
    private long amount;
    private String reason;
    private String status = "GRANTED";
    private Long offerId;
    private Long returnId;
    private String requestKey;
    private Instant createdAt;
}
