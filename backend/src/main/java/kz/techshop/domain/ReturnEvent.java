package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A step in the history of a return request. */
@Entity
@Table(name = "return_events")
@Getter @Setter @NoArgsConstructor
public class ReturnEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "return_id")
    private ReturnRequest request;
    @Enumerated(EnumType.STRING)
    private ReturnStatus status;
    private String note = "";
    private Long actorId;
    private Instant createdAt;
}
