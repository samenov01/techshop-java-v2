package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** An order that used an offer (cancelled orders are not counted). */
@Entity
@Table(name = "offer_uses")
@Getter @Setter @NoArgsConstructor
public class OfferUse {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "offer_id")
    private Long offerId;
    @Column(name = "order_id")
    private Long orderId;
}
