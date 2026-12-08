package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A shopper or an administrator. Only the BCrypt hash of the password is stored. */
@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String email;
    private String name;
    private String phone = "";
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    private Role role = Role.CUSTOMER;
    private Instant createdAt;

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
