package com.flowforge.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowforge.config.AppConfig;
import com.flowforge.config.FlowForgeProperties;
import com.flowforge.entity.OutboxEvent;
import com.flowforge.enums.OutboxStatus;
import com.flowforge.kafka.OutboxEnqueuedEvent;
import com.flowforge.kafka.WorkflowExecutionEvent;
import com.flowforge.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional outbox: the Kafka message is stored in SQL Server in the SAME transaction as the execution row.
 * It is sent after commit (see OutboxRelay), so a rollback never leaks an event and a Kafka outage never loses one.
 */
@Service
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxEventRepository outboxRepository;
    private final ApplicationEventPublisher publisher;
    private final FlowForgeProperties props;
    private final ObjectMapper mapper = AppConfig.plainMapper();

    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxEvent enqueue(WorkflowExecutionEvent event) {
        try {
            OutboxEvent saved = outboxRepository.save(OutboxEvent.builder()
                    .eventId(event.getEventId())
                    .topic(props.getKafka().getWorkflowExecutionTopic())
                    .messageKey(String.valueOf(event.getExecutionId()))
                    .payload(mapper.writeValueAsString(event))
                    .status(OutboxStatus.PENDING).attempts(0).build());
            publisher.publishEvent(new OutboxEnqueuedEvent(saved.getId())); // delivered AFTER_COMMIT
            return saved;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialise execution event", e);
        }
    }
}
