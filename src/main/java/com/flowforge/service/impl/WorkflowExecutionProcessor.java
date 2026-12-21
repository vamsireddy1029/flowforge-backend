package com.flowforge.service.impl;

import com.flowforge.engine.EngineResult;
import com.flowforge.engine.WorkflowEngine;
import com.flowforge.entity.WorkflowExecution;
import com.flowforge.entity.WorkflowStep;
import com.flowforge.enums.ExecutionStatus;
import com.flowforge.enums.WorkflowStatus;
import com.flowforge.kafka.WorkflowExecutionEvent;
import com.flowforge.redis.CacheNames;
import com.flowforge.redis.RedisCacheService;
import com.flowforge.repository.WorkflowExecutionRepository;
import com.flowforge.repository.WorkflowStepRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Executes one workflow run for a Kafka event.
 * Idempotency: the execution is "claimed" with an atomic PENDING -> RUNNING update. Duplicate or stale events
 * (redelivery, outbox re-send, old attempt) claim nothing and are ignored.
 * The workflow and its steps are always read from SQL Server here (never from Redis), so edits made after the
 * event was published are what runs.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowExecutionProcessor {

    private static final Duration LOCK_TTL = Duration.ofMinutes(15);

    private final WorkflowExecutionRepository executionRepository;
    private final WorkflowStepRepository stepRepository;
    private final WorkflowEngine engine;
    private final RedisCacheService redis;

    public void process(WorkflowExecutionEvent event) {
        Long id = event.getExecutionId();
        String lockKey = "execution:" + id + ":" + event.getAttempt();
        if (!redis.tryLock(lockKey, LOCK_TTL)) {
            log.info("Execution {} attempt {} is already being processed elsewhere, skipping", id, event.getAttempt());
            return;
        }
        try {
            if (executionRepository.claim(id, event.getAttempt(), LocalDateTime.now()) == 0) {
                log.info("Execution {} attempt {} not claimable (duplicate, stale or deleted event), skipping", id, event.getAttempt());
                return;
            }
            run(id);
        } finally {
            redis.unlock(lockKey);
        }
    }

    private void run(Long id) {
        log.info("Execution {} started", id);
        try {
            WorkflowExecution execution = executionRepository.findById(id).orElseThrow();
            if (execution.getWorkflow().getStatus() != WorkflowStatus.ACTIVE) {
                finish(id, new EngineResult(false, "Workflow is no longer ACTIVE"));
                return;
            }
            List<WorkflowStep> steps = stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(execution.getWorkflow().getId());
            EngineResult result = steps.isEmpty() ? new EngineResult(false, "Workflow has no steps") : engine.run(execution, steps);
            finish(id, result);
        } catch (Exception e) {
            log.error("Execution {} crashed", id, e);
            finish(id, new EngineResult(false, "Internal error: " + e.getClass().getSimpleName()));
        }
    }

    private void finish(Long id, EngineResult result) {
        WorkflowExecution execution = executionRepository.findById(id).orElse(null);
        if (execution == null) { // workflow deleted while running
            return;
        }
        execution.setStatus(result.success() ? ExecutionStatus.COMPLETED : ExecutionStatus.FAILED);
        execution.setCompletedAt(LocalDateTime.now());
        execution.setErrorMessage(result.errorMessage());
        executionRepository.save(execution);
        redis.clear(CacheNames.ANALYTICS);
        log.info("Execution {} finished: {}{}", id, execution.getStatus(), result.success() ? "" : " (" + result.errorMessage() + ")");
    }

    /** Safety net: a consumer that died mid-run would leave the execution RUNNING forever. */
    @Scheduled(fixedDelay = 300_000, initialDelay = 300_000)
    public void failStaleExecutions() {
        List<Long> stale = executionRepository.findStaleRunningIds(LocalDateTime.now().minusMinutes(30));
        for (Long id : stale) {
            if (executionRepository.markFailed(id, LocalDateTime.now(), "Execution timed out (no result after 30 minutes)") > 0) {
                log.warn("Execution {} marked FAILED: stuck in RUNNING for more than 30 minutes", id);
            }
        }
    }
}
