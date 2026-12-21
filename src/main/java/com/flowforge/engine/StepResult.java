package com.flowforge.engine;

import java.util.Map;

/** Output of a step. {@code stopWorkflow} ends the run successfully; remaining steps are logged as SKIPPED. */
public record StepResult(Map<String, Object> output, boolean stopWorkflow, String message) {

    public static StepResult of(Map<String, Object> output) {
        return new StepResult(output, false, null);
    }

    public static StepResult stop(Map<String, Object> output, String message) {
        return new StepResult(output, true, message);
    }
}
