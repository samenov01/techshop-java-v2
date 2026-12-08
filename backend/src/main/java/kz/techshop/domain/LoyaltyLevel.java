package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Loyalty tier: reached when completed purchases exceed the threshold; gives a bonus rate. */
@Entity
@Table(name = "loyalty_levels")
@Getter @Setter @NoArgsConstructor
public class LoyaltyLevel {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String nameRu;
    private String nameKk;
    private String nameEn;
    private long threshold;
    private int rate;
}
