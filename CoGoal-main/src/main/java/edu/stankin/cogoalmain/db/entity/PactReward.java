package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import java.time.Instant;

@Entity
@Table(name = "pact_rewards")
@NoArgsConstructor @AllArgsConstructor
public class PactReward {
    @Id private Long memberId;
    private int amount;
    private Instant createdAt;
}
