package kz.techshop.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A campaign the customer has already been told about. */
@Entity
@Table(name = "campaign_seen")
@Getter @Setter @NoArgsConstructor
public class CampaignSeen {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id")
    private Long userId;
    @Column(name = "offer_id")
    private Long offerId;
}
