package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A product added to the comparison list (at most three). */
@Entity
@Table(name = "product_comparisons")
@Getter @Setter @NoArgsConstructor
public class ProductComparison {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String ownerKey;
    @Column(name = "product_id")
    private Long productId;
    private Instant addedAt;
}
