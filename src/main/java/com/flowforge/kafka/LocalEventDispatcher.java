package com.flowforge.kafka;

import com.flowforge.service.impl.WorkflowExecutionProcessor;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Used when flowforge.kafka.enabled=false (free hosting without a Kafka broker):
 * executions run on a small in-process thread pool instead of a Kafka consumer.
 * The outbox row is still written in the same DB transaction, and the processor is idempotent.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "false")
public class LocalEventDispatcher implements EventDispatcher {
    private final WorkflowExecutionProcessor processor;
    private final ExecutorService pool = Executors.newFixedThreadPool(3);

    public LocalEventDispatcher(WorkflowExecutionProcessor processor) {
        this.processor = processor;
        log.info("Kafka disabled: workflow executions run in-process");
    }

    @Override
    public void dispatch(WorkflowExecutionEvent event) {
        pool.submit(() -> {
            try {
                processor.process(event);
            } catch (Exception e) {
                log.error("In-process execution {} failed", event.getExecutionId(), e);
            }
        });
    }

    @PreDestroy
    void shutdown() { pool.shutdown(); }
}
