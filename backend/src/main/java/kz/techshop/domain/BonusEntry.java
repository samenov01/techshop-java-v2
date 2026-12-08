package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Bonus ledger entry. The balance is the sum of amounts; sourceKey prevents double credit. */
@Entity
@Table(name = "bonus_entries")
@Getter @Setter @NoArgsConstructor
public class BonusEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    private long amount;
    private String reason;
    @Column(name = "order_id")
    private Long orderId;
    private long ref;
    private Instant createdAt;
    private String sourceKey;
}
