package edu.stankin.cogoalmain.db.repo;

import edu.stankin.cogoalmain.db.entity.*;
import org.springframework.data.jpa.repository.*;
import edu.stankin.cogoalmain.db.entity.States.*;
import org.springframework.data.domain.*;
import java.util.*;

public interface CheckInRepository extends JpaRepository<CheckIn, Long> {
    @Query("select c.pact.id from CheckIn c where c.id = :id")
    Optional<Long> pactId(Long id);

    @Query("""
        select c from CheckIn c where c.pact.id = :pact
          and (:stage is null or c.milestone.id = :stage)
          and (:member is null or c.member.id = :member)
          and (:status is null or c.status = :status)
        """)
    Page<CheckIn> history(Long pact, Long stage, Long member, ReportStatus status, Pageable page);
}
