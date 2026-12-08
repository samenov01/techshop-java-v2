package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Return of delivered goods for a refund or a replacement. */
@Entity
@Table(name = "return_requests")
@Getter @Setter @NoArgsConstructor
public class ReturnRequest {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;
    @Column(name = "product_id")
    private Long productId;
    private int quantity;
    @Enumerated(EnumType.STRING)
    private ReturnKind kind;
    @Enumerated(EnumType.STRING)
    private ReturnStatus status;
    private String reason;
    private String description;
    private String decision = "";
    @Enumerated(EnumType.STRING)
    private ItemCondition itemCondition;
    private Long refundMoney;
    private Long refundBonus;
    private Long reversedBonus;
    private Long refundRevenue;
    private Long createdBy;
    private Instant createdAt;
    private Instant updatedAt;

    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt, id")
    private List<ReturnEvent> events = new ArrayList<>();
}
