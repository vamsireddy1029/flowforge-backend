package com.flowforge.kafka;

import com.flowforge.config.FlowForgeProperties;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KafkaProducerServiceTest {

    @Mock KafkaTemplate<String, WorkflowExecutionEvent> template;

    @Test
    void publishesToConfiguredTopicUsingExecutionIdAsKey() throws Exception {
        WorkflowExecutionEvent event = WorkflowExecutionEvent.builder().eventId("e").executionId(12L).build();
        RecordMetadata md = new RecordMetadata(new TopicPartition("workflow-execution", 1), 0, 0, 0, 0, 0);
        when(template.send(anyString(), anyString(), any())).thenReturn(CompletableFuture.completedFuture(new SendResult<>(null, md)));

        new KafkaProducerService(template, new FlowForgeProperties()).sendAndWait(event);

        verify(template).send("workflow-execution", "12", event);
    }
}
