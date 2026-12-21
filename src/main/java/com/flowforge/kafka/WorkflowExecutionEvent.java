package com.flowforge.kafka;

import lombok.*;

import java.time.LocalDateTime;

/** Message published to the "workflow-execution" topic (JSON). The key is the execution id. */
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@ToString
public class WorkflowExecutionEvent {
    /** Unique per message; used for tracing and the outbox. */
    private String eventId;
    private Long executionId;
    private Long workflowId;
    private Long triggeredBy;
    /** Equals WorkflowExecution.retryCount at publish time. Stale or duplicate events are ignored by the consumer. */
    private int attempt;
    private LocalDateTime occurredAt;
}
