package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One technical characteristic of a product, such as dpi or capacity. */
@Entity
@Table(name = "product_specs")
@Getter @Setter @NoArgsConstructor
public class ProductSpec {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;
    private String specKey;
    private String specValue;
    private int sortOrder;
}
