package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Customer order. Amounts, bonus rate and loyalty level are frozen at checkout and never recalculated. */
@Entity
@Table(name = "orders")
@Getter @Setter @NoArgsConstructor
public class Order {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;
    private Instant createdAt;
    private String buyer;
    @Enumerated(EnumType.STRING)
    private OrderStatus status;
    @Enumerated(EnumType.STRING)
    private Payment payment;
    private long total;
    private String city;
    private String address;
    @Enumerated(EnumType.STRING)
    private DeliveryMethod method;
    private Instant eta;
    @Enumerated(EnumType.STRING)
    private Tender tender;
    private long goods;
    private long couponDiscount;
    private long fee;
    private long spent;
    private long earn;
    private long gift;
    private String couponCode = "";
    @Enumerated(EnumType.STRING)
    private Stage stage;
    private int bonusRate;
    private long autoDiscount;
    private String loyaltyLevel;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<OrderLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt, id")
    private List<OrderStatusEntry> history = new ArrayList<>();

    public Long userId() {
        return user.getId();
    }
}
