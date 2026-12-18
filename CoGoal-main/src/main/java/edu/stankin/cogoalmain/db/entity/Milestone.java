package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Entity
@Table(name = "milestones")
@Getter @Setter
public class Milestone {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Goal goal;
    private String title;
    private String description;
    private Instant deadline;
}
