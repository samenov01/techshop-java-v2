package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One product of an order with the prices and discount shares fixed at checkout. */
@Entity
@Table(name = "order_lines")
@Getter @Setter @NoArgsConstructor
public class OrderLine {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;
    private int sortOrder;
    @Column(name = "product_id")
    private Long productId;
    private String name;
    private int quantity;
    private long unitPrice;
    private long listPrice;
    private Long unitCost;
    private long couponShare;
    private long bonusShare;

    public long amount() {
        return unitPrice * quantity;
    }
}
