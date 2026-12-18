package edu.stankin.cogoalmain.kafka.consumer;

import edu.stankin.cogoalmain.kafka.event.DepositEvent;
import edu.stankin.cogoalmain.service.PactLifecycle;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.pact.payment-events", havingValue = "true")
public class DepositListener {
    private final ObjectMapper mapper;
    private final Validator validator;
    private final PactLifecycle lifecycle;

    @KafkaListener(topics = "${app.pact.results-topic:cogoal.deposits.results.v1}",
            groupId = "cogoal-main-deposits-v1", containerFactory = "depositKafkaListenerContainerFactory")
    public void receive(ConsumerRecord<String, String> record) {
        var e = mapper.readValue(record.value(), DepositEvent.class);
        if (e == null || !validator.validate(e).isEmpty() || !e.depositId().toString().equals(record.key())
                || e.paymentId() == null || e.paymentId().isBlank())
            throw new IllegalArgumentException("Invalid deposit event");
        var amount = new BigDecimal(e.amount());
        switch (e.status()) {
            case PAID -> lifecycle.paymentConfirmed(e.pactId(), e.userId(), e.depositId(), amount, e.paymentId());
            case REFUNDED, TRANSFERRED_TO_CHARITY ->
                    lifecycle.settled(e.pactId(), e.userId(), e.depositId(), amount, e.paymentId(), e.status());
            default -> throw new IllegalArgumentException("Unsupported deposit result");
        }
    }
}
