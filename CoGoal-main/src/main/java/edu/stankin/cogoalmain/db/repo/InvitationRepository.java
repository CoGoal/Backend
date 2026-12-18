package edu.stankin.cogoalmain.db.repo;

import edu.stankin.cogoalmain.db.entity.*;
import org.springframework.data.jpa.repository.*;
import edu.stankin.cogoalmain.db.entity.States.*;
import java.time.Instant;
import java.util.*;

public interface InvitationRepository extends JpaRepository<Invitation, Long> {
    @Query("select i.goal.id from Invitation i where i.id = :id")
    Optional<Long> goalId(Long id);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.id = :id")
    Optional<Invitation> lockDecision(Long id);

    List<Invitation> findBySenderIdAndStatusOrderByIdDesc(Long sender, InvitationStatus status);
    List<Invitation> findByRecipientIdAndStatusOrderByIdDesc(Long recipient, InvitationStatus status);
    List<Invitation> findByGoalAndStatus(Goal goal, InvitationStatus status);

    @Modifying
    @Query("update Invitation i set i.status = EXPIRED where i.status = PENDING and i.expiresAt <= :now")
    int expire(Instant now);
}
