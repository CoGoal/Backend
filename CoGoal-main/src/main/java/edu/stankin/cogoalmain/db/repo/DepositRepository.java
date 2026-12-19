package edu.stankin.cogoalmain.db.repo;

import edu.stankin.cogoalmain.db.entity.Deposit;
import edu.stankin.cogoalmain.db.entity.States.DepositStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;

public interface DepositRepository extends JpaRepository<Deposit, Long> {
    interface Pending {
        Long getDepositId();
        Long getPactId();
        Long getUserId();
        Long getCharityId();
        String getPaymentId();
        BigDecimal getAmount();
        DepositStatus getStatus();
    }

    @Query("""
        select d.id as depositId, g.pact.id as pactId, m.profile.id as userId,
               g.charity.id as charityId, d.paymentId as paymentId, d.amount as amount, d.status as status
        from Goal g join g.pact.members m join m.deposit d
        where d.published = false and d.status in (PENDING_PAYMENT, REFUND_PENDING, CHARITY_TRANSFER_PENDING)
          and (d.paymentId is null or d.paymentId not like 'local-demo:%')
        order by d.id
        """)
    List<Pending> outgoing(Pageable page);

    @Transactional
    @Modifying
    @Query("update Deposit d set d.published = true where d.id = :id and d.status = :status")
    void markPublished(Long id, DepositStatus status);
}
