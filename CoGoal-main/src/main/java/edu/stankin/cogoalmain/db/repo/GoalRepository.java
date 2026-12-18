package edu.stankin.cogoalmain.db.repo;

import edu.stankin.cogoalmain.db.entity.*;
import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;
import edu.stankin.cogoalmain.db.entity.States.*;
import org.springframework.data.domain.*;
import java.time.Instant;
import java.util.*;

public interface GoalRepository extends JpaRepository<Goal, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Goal g where g.id = :id and g.deleted = false")
    Optional<Goal> lockGoal(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Goal g where g.pact.id = :id")
    Optional<Goal> lockPact(Long id);

    Optional<Goal> findByPactId(Long id);

    @Query("""
        select g from Goal g where g.deleted = false and g.author.id <> :user
          and g.visibility = PUBLIC and g.pact.status = FORMING and g.deadline > :now
          and not exists (select s from Milestone s where s.goal = g and s.deadline <= :now)
          and (:category is null or g.category.id = :category)
          and (locate(lower(:term), lower(g.title)) > 0 or locate(lower(:term), g.author.usernameKey) > 0)
          and (cast(:until as timestamp) is null or g.deadline <= :until)
          and (:depositRange is null or (:depositRange = 'low' and g.depositAmount <= 200)
            or (:depositRange = 'medium' and g.depositAmount > 200 and g.depositAmount <= 500)
            or (:depositRange = 'high' and g.depositAmount > 500))
          and not exists (select m from Member m where m.pact = g.pact and m.profile.id = :user)
        """)
    Page<Goal> feed(Long user, Long category, String term, Instant now, Instant until, String depositRange, Pageable page);

    @Query("""
        select g from Goal g where g.author.id = :user and g.deleted = false
          and (:status is null or g.status = :status)
        """)
    Page<Goal> mine(Long user, GoalStatus status, Pageable page);

    @Query("""
        select g from Goal g join g.pact.members m where m.profile.id = :user
          and (g.deleted = false or g.pact.status <> FORMING)
          and (:status is null or g.pact.status = :status)
        """)
    Page<Goal> pacts(Long user, PactStatus status, Pageable page);

    @Query("select g.pact.id from Goal g where g.pact.nextCheckAt <= :now order by g.pact.nextCheckAt")
    List<Long> due(Instant now, Pageable page);

    @Query("select count(m) from Member m where m.profile.id = :user and m.status = :status and m.pact.status = COMPLETED")
    long countResults(Long user, MemberStatus status);

    @Query("select count(m) from Member m where m.profile.id = :user and m.pact.status = ACTIVE")
    long countActive(Long user);
}
