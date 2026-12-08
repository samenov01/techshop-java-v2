package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Warehouse journal entry: a change of sellable and defective stock with its reason. */
@Entity
@Table(name = "stock_movements")
@Getter @Setter @NoArgsConstructor
public class StockMovement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "product_id")
    private Long productId;
    private int delta;
    private int defectiveDelta;
    @Enumerated(EnumType.STRING)
    private MovementKind kind;
    private String reason = "";
    private int stockAfter;
    private int defectiveAfter;
    @Column(name = "order_id")
    private Long orderId;
    private Long returnId;
    private Long actorId;
    private Instant createdAt;
}
