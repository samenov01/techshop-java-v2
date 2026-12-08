package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** The shop answer to a review. */
@Entity
@Table(name = "review_replies")
@Getter @Setter @NoArgsConstructor
public class ReviewReply {
    @Id
    private Long reviewId;
    private Long adminId;
    private String body;
    private Instant createdAt;
    private Instant updatedAt;
}
