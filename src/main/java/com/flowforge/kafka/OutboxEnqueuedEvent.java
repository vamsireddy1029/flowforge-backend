package com.flowforge.kafka;

/** Spring application event raised inside the DB transaction that wrote an outbox row. */
public record OutboxEnqueuedEvent(Long outboxId) {}
