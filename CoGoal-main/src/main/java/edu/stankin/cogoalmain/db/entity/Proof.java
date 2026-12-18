package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import edu.stankin.cogoalmain.db.entity.States.*;

@Entity
@Table(name = "proofs")
@Getter @Setter
public class Proof {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private CheckIn report;
    @Enumerated(EnumType.STRING)
    private ProofType kind;
    private String fileUrl;
    private String externalUrl;
    private String description;
}
