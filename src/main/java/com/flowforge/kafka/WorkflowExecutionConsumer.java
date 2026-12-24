package com.flowforge.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.flowforge.service.impl.WorkflowExecutionProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes execution events. All members of the consumer group share the partitions of the topic,
 * so running several instances of the app scales execution horizontally.
 */
@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkflowExecutionConsumer {

    private final WorkflowExecutionProcessor processor;

    @KafkaListener(topics = "${flowforge.kafka.workflow-execution-topic:workflow-execution}",
            groupId = "${flowforge.kafka.consumer-group:flowforge-workflow-executors}",
            containerFactory = "kafkaListenerContainerFactory",
            autoStartup = "${flowforge.kafka.listener-auto-startup:true}")
    public void onMessage(ConsumerRecord<String, WorkflowExecutionEvent> record) {
        WorkflowExecutionEvent event = record.value();
        if (event == null || event.getExecutionId() == null) {
            // not retryable: IllegalArgumentException goes straight to the dead letter topic
            throw new IllegalArgumentException("Invalid workflow execution event at offset " + record.offset());
        }
        log.info("Received event {} for execution {} (attempt {}) from partition {} offset {}",
                event.getEventId(), event.getExecutionId(), event.getAttempt(), record.partition(), record.offset());
        processor.process(event);
    }
}
