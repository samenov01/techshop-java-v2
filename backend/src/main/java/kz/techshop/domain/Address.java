package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Delivery address of a customer. Exactly one address of a customer is the main one. */
@Entity
@Table(name = "addresses")
@Getter @Setter @NoArgsConstructor
public class Address {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    private String city;
    private String street;
    private String house;
    private String apartment = "";
    private String entrance = "";
    private String floor = "";
    private String note = "";
    private boolean main;
}
