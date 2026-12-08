package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Internal note of an administrator about a customer. */
@Entity
@Table(name = "customer_notes")
@Getter @Setter @NoArgsConstructor
public class CustomerNote {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    private Long adminId;
    private String body;
    private Instant createdAt;
}
