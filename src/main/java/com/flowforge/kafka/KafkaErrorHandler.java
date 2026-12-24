package com.flowforge.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.flowforge.config.FlowForgeProperties;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Consumer error policy: retry a failing message a few times with a fixed back-off, then publish it to
 * "workflow-execution.DLT" and move on, so one poison message can never block a partition.
 * (Business failures of workflow steps are NOT exceptions here: they are stored as FAILED executions.)
 */
@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
@Configuration
public class KafkaErrorHandler {

    @Bean
    public DefaultErrorHandler kafkaConsumerErrorHandler(KafkaTemplate<String, WorkflowExecutionEvent> kafkaTemplate,
                                                         KafkaTemplate<String, byte[]> rawKafkaTemplate,
                                                         FlowForgeProperties props) {
        // order matters: raw bytes (deserialization failures) first, everything else second
        Map<Class<?>, KafkaOperations<?, ?>> templates = new LinkedHashMap<>();
        templates.put(byte[].class, rawKafkaTemplate);
        templates.put(Object.class, kafkaTemplate);

        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(templates,
                (record, ex) -> new TopicPartition(props.getKafka().getDeadLetterTopic(), -1));

        FixedBackOff backOff = new FixedBackOff(props.getKafka().getConsumerRetryBackoffMs(),
                props.getKafka().getConsumerRetryAttempts());
        DefaultErrorHandler handler = new DefaultErrorHandler((record, ex) -> {
            log.error("Giving up on Kafka record topic={} partition={} offset={}: {} -> sending to dead letter topic",
                    record.topic(), record.partition(), record.offset(), ex.getMessage());
            recoverer.accept(record, ex);
        }, backOff);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        handler.setRetryListeners((record, ex, attempt) ->
                log.warn("Retrying Kafka record offset={} (delivery attempt {}): {}", record.offset(), attempt, ex.getMessage()));
        return handler;
    }
}
