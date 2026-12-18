package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.time.Instant;

@Entity
@Table(name = "pact_members")
@Getter @Setter
public class Member {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Pact pact;
    @ManyToOne(fetch = FetchType.LAZY)
    private UserProfile profile;
    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private Deposit deposit;
    @Enumerated(EnumType.STRING)
    private MemberStatus status = MemberStatus.ACTIVE;
    private boolean voted;
    private Instant joinedAt;
}
