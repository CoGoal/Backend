package edu.stankin.cogoalmain.db.repo;

import edu.stankin.cogoalmain.db.entity.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.*;
import java.util.*;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    @Query("""
        select m from ChatMessage m where m.pact.id = :id
          and (:before is null or m.id < :before) and (:after is null or m.id > :after)
        """)
    List<ChatMessage> history(Long id, Long before, Long after, Pageable page);
}
