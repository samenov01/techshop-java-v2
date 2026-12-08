package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** "Notify me when it is back in stock" request. */
@Entity
@Table(name = "stock_subscriptions")
@Getter @Setter @NoArgsConstructor
public class StockSubscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "product_id")
    private Long productId;
    private Instant createdAt;
}
