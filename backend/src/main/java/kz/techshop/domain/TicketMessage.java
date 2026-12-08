package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** One message in a support conversation. */
@Entity
@Table(name = "ticket_messages")
@Getter @Setter @NoArgsConstructor
public class TicketMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id")
    private Ticket ticket;
    private Long authorId;
    @Enumerated(EnumType.STRING)
    private Role authorRole;
    private String body;
    private Instant createdAt;
    private Instant readAt;
}
