package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** Catalog item. Stock changes only through the warehouse journal (StockService). */
@Entity
@Table(name = "products")
@Getter @Setter @NoArgsConstructor
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private int sortOrder;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "category")
    private Category category;
    private String name;
    private String description = "";
    private String descriptionKk = "";
    private String descriptionEn = "";
    private long price;
    private int stock;
    private int discount;
    private String image;
    private boolean active = true;
    private String sku;
    private String model = "";
    private String subcategory = "";
    private Long cost;
    private int warrantyMonths = 12;
    private int minStock = 2;
    private int defective;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<ProductSpec> specs = new ArrayList<>();

    /** Brand is the first word of the name, as in the mobile app ("Logitech G Pro X" -> "Logitech"). */
    public String brand() {
        String trimmed = name.trim();
        int space = trimmed.indexOf(' ');
        return space < 0 ? trimmed : trimmed.substring(0, space);
    }

    /** Price after the product discount, rounded to whole tiyn. */
    public long discountedPrice() {
        return Math.round(price * (100 - discount) / 100.0);
    }

    public String categoryCode() {
        return category.getCode();
    }
}
