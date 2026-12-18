package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "goals")
@Getter @Setter
public class Goal {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private UserProfile author;
    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;
    @ManyToOne(fetch = FetchType.LAZY)
    private Charity charity;
    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private Pact pact;
    private String title;
    private String description;
    private Instant deadline;
    @Column(precision = 19, scale = 2)
    private BigDecimal depositAmount;
    @Enumerated(EnumType.STRING)
    private GoalStatus status = GoalStatus.ACTIVE;
    @Enumerated(EnumType.STRING)
    private Visibility visibility = Visibility.PUBLIC;
    private Instant createdAt;
    private Instant updatedAt;
    private boolean deleted;

    @OneToMany(mappedBy = "goal", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("deadline, id")
    private List<Milestone> milestones = new ArrayList<>();

    public boolean editable() {
        return pact.getStatus() == PactStatus.FORMING && pact.getMembers().size() == 1;
    }
}
