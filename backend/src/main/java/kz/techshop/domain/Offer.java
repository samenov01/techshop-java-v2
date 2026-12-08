package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

/** Promotion: automatic campaign, coupon code, personal offer or compensation coupon. */
@Entity
@Table(name = "offers")
@Getter @Setter @NoArgsConstructor
public class Offer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String code;
    @Enumerated(EnumType.STRING)
    private OfferEffect effect;
    private long amount;
    @Enumerated(EnumType.STRING)
    private OfferScope scope = OfferScope.ALL;
    private String target = "";
    private LocalDate starts;
    private LocalDate ends;
    private long minimum;
    private int maxUses;
    private boolean active = true;
    @Column(name = "user_id")
    private Long userId;
    @Enumerated(EnumType.STRING)
    private ItemScope itemScope = ItemScope.ALL;
    private String itemTarget = "";
    private int perUserLimit;
    @Enumerated(EnumType.STRING)
    private OfferSource source = OfferSource.CAMPAIGN;
    private Instant createdAt;
}
