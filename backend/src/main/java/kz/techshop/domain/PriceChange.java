package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A change of price, discount or purchase cost of a product. */
@Entity
@Table(name = "price_history")
@Getter @Setter @NoArgsConstructor
public class PriceChange {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "product_id")
    private Long productId;
    private long oldPrice;
    private long newPrice;
    private int oldDiscount;
    private int newDiscount;
    private Long oldCost;
    private Long newCost;
    private Long actorId;
    private Instant createdAt;
}
