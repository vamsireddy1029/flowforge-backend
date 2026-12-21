package com.flowforge.kafka;

import com.flowforge.engine.EngineResult;
import com.flowforge.engine.WorkflowEngine;
import com.flowforge.entity.Workflow;
import com.flowforge.entity.WorkflowExecution;
import com.flowforge.entity.WorkflowStep;
import com.flowforge.enums.ExecutionStatus;
import com.flowforge.enums.WorkflowStatus;
import com.flowforge.redis.RedisCacheService;
import com.flowforge.repository.WorkflowExecutionRepository;
import com.flowforge.repository.WorkflowStepRepository;
import com.flowforge.service.impl.WorkflowExecutionProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkflowExecutionProcessorTest {

    @Mock WorkflowExecutionRepository executionRepository;
    @Mock WorkflowStepRepository stepRepository;
    @Mock WorkflowEngine engine;
    @Mock RedisCacheService redis;

    private WorkflowExecutionProcessor processor;
    private WorkflowExecution execution;
    private final WorkflowExecutionEvent event = WorkflowExecutionEvent.builder().executionId(5L).workflowId(1L).attempt(0).build();

    @BeforeEach
    void setUp() {
        processor = new WorkflowExecutionProcessor(executionRepository, stepRepository, engine, redis);
        execution = WorkflowExecution.builder().id(5L).status(ExecutionStatus.RUNNING)
                .workflow(Workflow.builder().id(1L).name("wf").status(WorkflowStatus.ACTIVE).build()).build();
        lenient().when(redis.tryLock(anyString(), any(Duration.class))).thenReturn(true);
    }

    @Test
    void duplicateOrStaleEventIsIgnored() {
        when(executionRepository.claim(eq(5L), eq(0), any())).thenReturn(0);

        processor.process(event);

        verifyNoInteractions(engine, stepRepository);
        verify(executionRepository, never()).save(any());
        verify(redis).unlock(anyString());
    }

    @Test
    void successfulRunMarksExecutionCompleted() {
        when(executionRepository.claim(eq(5L), eq(0), any())).thenReturn(1);
        when(executionRepository.findById(5L)).thenReturn(Optional.of(execution));
        when(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(1L)).thenReturn(List.of(new WorkflowStep()));
        when(engine.run(eq(execution), anyList())).thenReturn(new EngineResult(true, null));

        processor.process(event);

        assertThat(execution.getStatus()).isEqualTo(ExecutionStatus.COMPLETED);
        assertThat(execution.getCompletedAt()).isBeforeOrEqualTo(LocalDateTime.now());
        verify(executionRepository).save(execution);
    }

    @Test
    void failedStepMarksExecutionFailedWithMessage() {
        when(executionRepository.claim(eq(5L), eq(0), any())).thenReturn(1);
        when(executionRepository.findById(5L)).thenReturn(Optional.of(execution));
        when(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(1L)).thenReturn(List.of(new WorkflowStep()));
        when(engine.run(eq(execution), anyList())).thenReturn(new EngineResult(false, "Step 'x' failed: boom"));

        processor.process(event);

        assertThat(execution.getStatus()).isEqualTo(ExecutionStatus.FAILED);
        assertThat(execution.getErrorMessage()).contains("boom");
    }

    @Test
    void engineCrashNeverLeavesExecutionRunning() {
        when(executionRepository.claim(eq(5L), eq(0), any())).thenReturn(1);
        when(executionRepository.findById(5L)).thenReturn(Optional.of(execution));
        when(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(1L)).thenReturn(List.of(new WorkflowStep()));
        when(engine.run(any(), anyList())).thenThrow(new IllegalStateException("db down"));

        processor.process(event);

        assertThat(execution.getStatus()).isEqualTo(ExecutionStatus.FAILED);
    }

    @Test
    void inactiveWorkflowFailsTheExecutionWithoutRunningSteps() {
        execution.getWorkflow().setStatus(WorkflowStatus.INACTIVE);
        when(executionRepository.claim(eq(5L), eq(0), any())).thenReturn(1);
        when(executionRepository.findById(5L)).thenReturn(Optional.of(execution));

        processor.process(event);

        assertThat(execution.getStatus()).isEqualTo(ExecutionStatus.FAILED);
        verifyNoInteractions(engine);
    }

    @Test
    void eventLockedByAnotherInstanceIsSkipped() {
        when(redis.tryLock(anyString(), any(Duration.class))).thenReturn(false);

        processor.process(event);

        verify(executionRepository, never()).claim(anyLong(), anyInt(), any());
    }
}
