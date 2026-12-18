package edu.stankin.cogoalmain.service;

import java.time.Instant;
import edu.stankin.cogoalmain.db.repo.GoalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.*;

@Slf4j
@Service
@EnableScheduling
@RequiredArgsConstructor
public class PactScheduler {
    private final GoalRepository goals;
    private final InvitationService invitations;
    private final PactLifecycle lifecycle;

    @Scheduled(fixedDelayString = "${app.pact.scan-ms:60000}", initialDelayString = "${app.pact.scan-ms:60000}")
    public void checkDeadlines() {
        Instant now = Instant.now();
        invitations.expire(now);
        for (var id : goals.due(now, PageRequest.of(0, 200))) {
            try {
                lifecycle.tick(id, now);
            } catch (RuntimeException e) {
                log.error("Не удалось проверить пакт {}", id, e);
            }
        }
    }
}
