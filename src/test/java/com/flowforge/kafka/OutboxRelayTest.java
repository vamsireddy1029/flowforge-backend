package com.flowforge.kafka;

import com.flowforge.config.AppConfig;
import com.flowforge.config.FlowForgeProperties;
import com.flowforge.entity.OutboxEvent;
import com.flowforge.enums.OutboxStatus;
import com.flowforge.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    @Mock OutboxEventRepository repository;
    @Mock KafkaProducerService producer;

    private OutboxEvent outbox() throws Exception {
        WorkflowExecutionEvent e = WorkflowExecutionEvent.builder().eventId("e1").executionId(9L).workflowId(1L).attempt(0)
                .occurredAt(LocalDateTime.now()).build();
        return OutboxEvent.builder().id(1L).eventId("e1").status(OutboxStatus.PENDING)
                .payload(AppConfig.plainMapper().writeValueAsString(e)).build();
    }

    private OutboxRelay relay() {
        return new OutboxRelay(repository, producer, new FlowForgeProperties());
    }

    @Test
    void sentEventIsPublishedToKafkaAndMarkedSent() throws Exception {
        OutboxEvent outbox = outbox();
        when(repository.findById(1L)).thenReturn(Optional.of(outbox));

        relay().onEnqueued(new OutboxEnqueuedEvent(1L));

        ArgumentCaptor<WorkflowExecutionEvent> sent = ArgumentCaptor.forClass(WorkflowExecutionEvent.class);
        verify(producer).sendAndWait(sent.capture());
        assertThat(sent.getValue().getExecutionId()).isEqualTo(9L);
        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(outbox.getSentAt()).isNotNull();
    }

    @Test
    void kafkaOutageKeepsEventPendingForTheScheduler() throws Exception {
        OutboxEvent outbox = outbox();
        doThrow(new RuntimeException("broker down")).when(producer).sendAndWait(any());
        when(repository.findByStatusAndCreatedAtBeforeOrderByIdAsc(any(), any(), any())).thenReturn(List.of(outbox));

        relay().relayPending();

        assertThat(outbox.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(outbox.getAttempts()).isEqualTo(1);
        assertThat(outbox.getLastError()).contains("broker down");
        verify(repository).save(outbox);
    }
}
