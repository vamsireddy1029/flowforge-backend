package com.flowforge.kafka;

/** Delivers a queued execution event to whatever runs workflows (Kafka consumer, or in-process executor). */
public interface EventDispatcher {
    void dispatch(WorkflowExecutionEvent event) throws Exception;
}
