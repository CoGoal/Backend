package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "check_ins")
@Getter @Setter
public class CheckIn {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Pact pact;
    @ManyToOne(fetch = FetchType.LAZY)
    private Member member;
    @ManyToOne(fetch = FetchType.LAZY)
    private Milestone milestone;
    private int attempt;
    @Enumerated(EnumType.STRING)
    private ReportStatus status = ReportStatus.PENDING;
    private String note;
    private Instant submittedAt;
    private Instant autoApproveAt;
    private Instant resolvedAt;
    @ManyToOne(fetch = FetchType.LAZY)
    private UserProfile reviewer;
    private String reviewNote;

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<Proof> proofs = new ArrayList<>();

    public boolean approved() {
        return status == ReportStatus.APPROVED || status == ReportStatus.AUTO_APPROVED;
    }
}
