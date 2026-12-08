package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Login session. The raw token is given to the client once; only its SHA-256 hash is kept. */
@Entity
@Table(name = "auth_tokens")
@Getter @Setter @NoArgsConstructor
public class AuthToken {
    @Id
    private String tokenHash;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id")
    private User user;
    private Instant createdAt;
    private Instant expiresAt;
}
