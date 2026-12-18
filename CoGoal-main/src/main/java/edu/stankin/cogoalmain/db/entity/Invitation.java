package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.time.Instant;

@Entity
@Table(name = "invitations")
@Getter @Setter
public class Invitation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Goal goal;
    @ManyToOne(fetch = FetchType.LAZY)
    private UserProfile sender;
    @ManyToOne(fetch = FetchType.LAZY)
    private UserProfile recipient;
    @Enumerated(EnumType.STRING)
    private Kind kind;
    @Enumerated(EnumType.STRING)
    private InvitationStatus status = InvitationStatus.PENDING;
    private String message;
    private String reason;
    private Instant createdAt;
    private Instant expiresAt;
}
