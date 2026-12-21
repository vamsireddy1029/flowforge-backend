package com.flowforge.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowforge.config.AppConfig;
import com.flowforge.config.FlowForgeProperties;
import com.flowforge.entity.OutboxEvent;
import com.flowforge.enums.OutboxStatus;
import com.flowforge.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Moves outbox rows to Kafka.
 * 1) Fast path: right after the DB transaction commits.
 * 2) Safety net: a scheduler re-sends rows that are still PENDING (Kafka was down, app crashed...).
 * Delivery is at-least-once; the consumer is idempotent.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventRepository outboxRepository;
    private final KafkaProducerService producerService;
    private final FlowForgeProperties props;
    private final ObjectMapper mapper = AppConfig.plainMapper();

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onEnqueued(OutboxEnqueuedEvent event) {
        outboxRepository.findById(event.outboxId()).ifPresent(this::relay);
    }

    @Scheduled(fixedDelayString = "${flowforge.outbox.relay-interval-ms:3000}", initialDelayString = "${flowforge.outbox.relay-interval-ms:3000}")
    public void relayPending() {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(props.getOutbox().getMinAgeSeconds());
        List<OutboxEvent> pending = outboxRepository
                .findByStatusAndCreatedAtBeforeOrderByIdAsc(OutboxStatus.PENDING, cutoff, PageRequest.of(0, 50));
        if (!pending.isEmpty()) {
            log.info("Outbox relay: {} pending event(s) to send", pending.size());
            pending.forEach(this::relay);
        }
    }

    void relay(OutboxEvent outbox) {
        if (outbox.getStatus() == OutboxStatus.SENT) {
            return;
        }
        try {
            producerService.sendAndWait(mapper.readValue(outbox.getPayload(), WorkflowExecutionEvent.class));
            outbox.setStatus(OutboxStatus.SENT);
            outbox.setSentAt(LocalDateTime.now());
            outbox.setLastError(null);
        } catch (Exception e) {
            outbox.setAttempts(outbox.getAttempts() + 1);
            String msg = String.valueOf(e.getMessage());
            outbox.setLastError(msg.length() > 900 ? msg.substring(0, 900) : msg);
            log.warn("Outbox event {} not sent (attempt {}): {}. Will retry", outbox.getEventId(), outbox.getAttempts(), msg);
        }
        outboxRepository.save(outbox);
    }
}
