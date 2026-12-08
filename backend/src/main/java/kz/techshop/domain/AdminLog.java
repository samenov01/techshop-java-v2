package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Administrator journal entry. Insert-only: there is no API to change or delete it. */
@Entity
@Table(name = "admin_logs")
@Getter @Setter @NoArgsConstructor
public class AdminLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long adminId;
    private String action;
    private String entity;
    private Long entityId;
    private String oldValue;
    private String newValue;
    private String reason = "";
    private Instant createdAt;
}
