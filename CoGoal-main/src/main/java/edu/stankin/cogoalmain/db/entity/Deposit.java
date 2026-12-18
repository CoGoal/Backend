package edu.stankin.cogoalmain.db.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "deposits")
@Getter @Setter
public class Deposit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(precision = 19, scale = 2)
    private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    private DepositStatus status = DepositStatus.PENDING_PAYMENT;
    private String paymentId;
    private boolean published;
    private Instant createdAt;
    private Instant updatedAt;
}
