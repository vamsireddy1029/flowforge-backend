package com.flowforge.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.flowforge.config.FlowForgeProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaProducerService {

    private final KafkaTemplate<String, WorkflowExecutionEvent> kafkaTemplate;
    private final FlowForgeProperties props;

    /** Asynchronous send; the key is the execution id so all events of one execution stay in one partition. */
    public CompletableFuture<SendResult<String, WorkflowExecutionEvent>> send(WorkflowExecutionEvent event) {
        String topic = props.getKafka().getWorkflowExecutionTopic();
        return kafkaTemplate.send(topic, String.valueOf(event.getExecutionId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish event {} for execution {}: {}", event.getEventId(), event.getExecutionId(), ex.getMessage());
                    } else {
                        log.info("Published event {} for execution {} to {}-{}@{}", event.getEventId(), event.getExecutionId(),
                                result.getRecordMetadata().topic(), result.getRecordMetadata().partition(),
                                result.getRecordMetadata().offset());
                    }
                });
    }

    /** Blocks until the broker acknowledged the message. Throws if it could not be delivered. */
    public void sendAndWait(WorkflowExecutionEvent event) throws Exception {
        send(event).get(15, TimeUnit.SECONDS);
    }
}
