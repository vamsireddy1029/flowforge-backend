package com.flowforge.engine;

import com.flowforge.entity.ExecutionLog;
import com.flowforge.entity.WorkflowExecution;
import com.flowforge.entity.WorkflowStep;
import com.flowforge.enums.LogStatus;
import com.flowforge.mapper.JsonHelper;
import com.flowforge.repository.ExecutionLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Runs the steps of one execution strictly in order and writes one ExecutionLog row per step.
 * Each log row is saved as soon as it changes, so progress is visible while the run is in flight.
 * The first failing step stops the run and marks the result as failed; later steps are logged as SKIPPED.
 * This class deliberately has no transaction: a failure must never roll back the logs written so far.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkflowEngine {

    private static final Pattern SENSITIVE_KEY = Pattern.compile("(?i).*(authorization|cookie|token|secret|password|api[-_]?key).*");
    private static final int MAX_JSON_CHARS = 90_000;

    private final StepExecutorRegistry registry;
    private final TemplateResolver templates;
    private final ExecutionLogRepository logRepository;
    private final JsonHelper json;

    public EngineResult run(WorkflowExecution execution, List<WorkflowStep> steps) {
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("trigger", json.toMap(execution.getInputPayload()));
        variables.put("steps", new LinkedHashMap<String, Object>());
        variables.put("vars", new LinkedHashMap<String, Object>());
        variables.put("workflow", Map.of("id", execution.getWorkflow().getId(), "name", execution.getWorkflow().getName()));
        variables.put("execution", Map.of("id", execution.getId(), "attempt", execution.getRetryCount()));

        String error = null;
        boolean stopped = false;
        String skipReason = null;

        for (WorkflowStep step : steps) {
            if (error != null || stopped) {
                saveSkipped(execution, step, skipReason);
                continue;
            }
            ExecutionLog logRow = logRepository.save(ExecutionLog.builder()
                    .execution(execution).stepId(step.getId()).stepName(step.getStepName())
                    .stepOrder(step.getStepOrder()).attempt(execution.getRetryCount())
                    .status(LogStatus.RUNNING).startedAt(LocalDateTime.now()).build());
            try {
                Map<String, Object> config = json.toMap(step.getConfiguration());
                Map<String, Object> resolved = templates.resolve(config, variables);
                logRow.setInputData(limit(json.toJson(mask(resolved))));
                logRepository.save(logRow);

                StepResult result = registry.get(step.getStepType())
                        .execute(new StepContext(execution.getId(), resolved, variables));
                recordOutput(variables, step, result.output());
                logRow.setStatus(LogStatus.SUCCESS);
                logRow.setOutputData(limit(json.toJson(result.output())));
                if (result.stopWorkflow()) {
                    stopped = true;
                    skipReason = result.message();
                    logRow.setErrorMessage(result.message()); // informational for a stopped run
                }
            } catch (Exception e) {
                String message = e instanceof StepExecutionException ? e.getMessage()
                        : "Unexpected error: " + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
                log.warn("Execution {} step '{}' failed: {}", execution.getId(), step.getStepName(), message);
                logRow.setStatus(LogStatus.FAILED);
                logRow.setErrorMessage(truncate(message, 1900));
                error = "Step '" + step.getStepName() + "' failed: " + message;
            }
            logRow.setCompletedAt(LocalDateTime.now());
            logRepository.save(logRow);
        }
        return new EngineResult(error == null, error == null ? null : truncate(error, 1900));
    }

    @SuppressWarnings("unchecked")
    private void recordOutput(Map<String, Object> variables, WorkflowStep step, Map<String, Object> output) {
        Map<String, Object> stepsVar = (Map<String, Object>) variables.get("steps");
        stepsVar.put(step.getStepName(), output);                      // {{steps.<name>.field}}
        stepsVar.put(String.valueOf(step.getStepOrder()), output);     // {{steps.<order>.field}}
    }

    private void saveSkipped(WorkflowExecution execution, WorkflowStep step, String reason) {
        logRepository.save(ExecutionLog.builder().execution(execution).stepId(step.getId()).stepName(step.getStepName())
                .stepOrder(step.getStepOrder()).attempt(execution.getRetryCount()).status(LogStatus.SKIPPED)
                .errorMessage(reason == null ? "Skipped because an earlier step failed" : "Skipped: " + reason)
                .startedAt(LocalDateTime.now()).completedAt(LocalDateTime.now()).build());
    }

    /** Hides values of keys like Authorization / token / password before the config is stored in the log. */
    @SuppressWarnings("unchecked")
    private Object mask(Object value) {
        if (value instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            ((Map<String, Object>) m).forEach((k, v) -> out.put(k, SENSITIVE_KEY.matcher(k).matches() ? "***" : mask(v)));
            return out;
        }
        if (value instanceof List<?> l) {
            return l.stream().map(this::mask).toList();
        }
        return value;
    }

    private String limit(String jsonText) {
        if (jsonText != null && jsonText.length() > MAX_JSON_CHARS) {
            return json.toJson(Map.of("truncated", true, "preview", jsonText.substring(0, 2000)));
        }
        return jsonText;
    }

    private static String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
