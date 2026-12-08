package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Support conversation between a customer and the shop. */
@Entity
@Table(name = "tickets")
@Getter @Setter @NoArgsConstructor
public class Ticket {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;
    @Column(name = "order_id")
    private Long orderId;
    @Enumerated(EnumType.STRING)
    private TicketTopic topic = TicketTopic.OTHER;
    @Enumerated(EnumType.STRING)
    private TicketStatus status = TicketStatus.NEW;
    @Enumerated(EnumType.STRING)
    private TicketPriority priority = TicketPriority.NORMAL;
    private Instant createdAt;
    private Instant updatedAt;

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt, id")
    private List<TicketMessage> messages = new ArrayList<>();
}
