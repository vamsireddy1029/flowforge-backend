package com.flowforge.engine;

import com.flowforge.config.FlowForgeProperties;
import com.flowforge.engine.executors.*;
import com.flowforge.entity.ExecutionLog;
import com.flowforge.entity.Workflow;
import com.flowforge.entity.WorkflowExecution;
import com.flowforge.entity.WorkflowStep;
import com.flowforge.enums.LogStatus;
import com.flowforge.enums.StepType;
import com.flowforge.mapper.JsonHelper;
import com.flowforge.repository.ExecutionLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkflowEngineTest {

    private final JsonHelper json = new JsonHelper();
    private final List<ExecutionLog> saved = new ArrayList<>();
    private WorkflowEngine engine;
    private WorkflowExecution execution;

    @BeforeEach
    void setUp() {
        FlowForgeProperties props = new FlowForgeProperties();
        ExecutionLogRepository logs = mock(ExecutionLogRepository.class);
        when(logs.save(any(ExecutionLog.class))).thenAnswer(inv -> {
            ExecutionLog l = inv.getArgument(0);
            if (!saved.contains(l)) {
                saved.add(l);
            }
            return l;
        });
        StepExecutorRegistry registry = new StepExecutorRegistry(List.of(new TriggerStepExecutor(), new ConditionStepExecutor(),
                new DelayStepExecutor(props), new ActionStepExecutor(), new HttpRequestStepExecutor(props)));
        engine = new WorkflowEngine(registry, new TemplateResolver(), logs, json);
        execution = WorkflowExecution.builder().id(7L).retryCount(0).inputPayload("{\"name\":\"Ada\"}")
                .workflow(Workflow.builder().id(1L).name("wf").build()).build();
    }

    private WorkflowStep step(long id, int order, StepType type, String config) {
        return WorkflowStep.builder().id(id).stepName("s" + order).stepOrder(order).stepType(type).configuration(config).build();
    }

    @Test
    void runsStepsInOrderAndPassesDataBetweenSteps() {
        EngineResult result = engine.run(execution, List.of(
                step(1, 1, StepType.TRIGGER, "{}"),
                step(2, 2, StepType.ACTION, "{\"action\":\"SET_VARIABLE\",\"name\":\"who\",\"value\":\"{{trigger.name}}\"}"),
                step(3, 3, StepType.CONDITION, "{\"left\":\"{{vars.who}}\",\"operator\":\"EQUALS\",\"right\":\"Ada\",\"onFalse\":\"FAIL\"}")));
        assertThat(result.success()).isTrue();
        assertThat(saved).extracting(ExecutionLog::getStatus).containsOnly(LogStatus.SUCCESS);
        assertThat(saved).extracting(ExecutionLog::getStepOrder).containsExactly(1, 2, 3);
    }

    @Test
    void failingStepFailsTheRunAndSkipsTheRest() {
        EngineResult result = engine.run(execution, List.of(
                step(1, 1, StepType.ACTION, "{\"action\":\"FAIL\",\"message\":\"boom\"}"),
                step(2, 2, StepType.ACTION, "{\"action\":\"LOG\",\"message\":\"never\"}")));
        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("s1").contains("boom");
        assertThat(saved).extracting(ExecutionLog::getStatus).containsExactly(LogStatus.FAILED, LogStatus.SKIPPED);
    }

    @Test
    void falseConditionStopsWorkflowSuccessfully() {
        EngineResult result = engine.run(execution, List.of(
                step(1, 1, StepType.CONDITION, "{\"left\":\"1\",\"operator\":\"EQUALS\",\"right\":\"2\"}"),
                step(2, 2, StepType.ACTION, "{\"action\":\"LOG\",\"message\":\"never\"}")));
        assertThat(result.success()).isTrue();
        assertThat(saved).extracting(ExecutionLog::getStatus).containsExactly(LogStatus.SUCCESS, LogStatus.SKIPPED);
    }

    @Test
    void sensitiveConfigValuesAreMaskedInLogs() {
        engine.run(execution, List.of(step(1, 1, StepType.ACTION,
                "{\"action\":\"LOG\",\"message\":\"x\",\"apiKey\":\"super-secret\"}")));
        assertThat(saved.get(0).getInputData()).contains("***").doesNotContain("super-secret");
    }
}
