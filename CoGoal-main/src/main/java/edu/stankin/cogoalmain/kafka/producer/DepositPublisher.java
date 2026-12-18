package edu.stankin.cogoalmain.kafka.producer;

import edu.stankin.cogoalmain.db.repo.DepositRepository;
import edu.stankin.cogoalmain.kafka.event.DepositEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.pact.payment-events", havingValue = "true")
public class DepositPublisher {
    private final DepositRepository deposits;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    @Value("${app.pact.commands-topic:cogoal.deposits.commands.v1}") private String topic;

    // At least once. Consumers must deduplicate on (depositId, status).
    @Scheduled(fixedDelayString = "${app.pact.publish-ms:5000}")
    public void publish() {
        for (var task : deposits.outgoing(PageRequest.of(0, 100))) {
            try {
                var event = DepositEvent.from(task);
                kafka.send(topic, event.depositId().toString(), mapper.writeValueAsString(event))
                        .get(20, TimeUnit.SECONDS);
                deposits.markPublished(event.depositId(), event.status());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Не удалось отправить событие залога {}", task.getDepositId(), e);
                return;
            }
        }
    }
}
