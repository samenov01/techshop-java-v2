package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Product category with names in the three interface languages. */
@Entity
@Table(name = "categories")
@Getter @Setter @NoArgsConstructor
public class Category {
    @Id
    private String code;
    private int sortOrder;
    private String nameRu;
    private String nameKk;
    private String nameEn;
}
