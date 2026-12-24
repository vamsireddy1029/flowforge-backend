package com.flowforge.kafka;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Default: publish to Kafka and wait for the broker acknowledgement. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "flowforge.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class KafkaEventDispatcher implements EventDispatcher {
    private final KafkaProducerService producer;

    @Override
    public void dispatch(WorkflowExecutionEvent event) throws Exception {
        producer.sendAndWait(event);
    }
}
