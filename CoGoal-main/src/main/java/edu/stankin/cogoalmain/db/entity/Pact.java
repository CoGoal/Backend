package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.util.*;
import java.time.Instant;

@Entity
@Table(name = "pacts")
@Getter @Setter
public class Pact {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private PactStatus status = PactStatus.FORMING;
    private int participantLimit;
    private int rewardCoins;
    private Instant nextCheckAt;

    @OneToMany(mappedBy = "pact", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<Member> members = new ArrayList<>();

    @OneToMany(mappedBy = "pact")
    @OrderBy("id desc")
    private List<CheckIn> reports = new ArrayList<>();

    public Optional<Member> member(Long user) {
        return members.stream().filter(m -> m.getProfile().getId().equals(user)).findFirst();
    }
}
