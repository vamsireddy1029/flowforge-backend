package com.flowforge.engine;

import com.flowforge.enums.StepType;

import java.util.Map;

/**
 * One implementation per step type. To add an integration, create a new @Component implementing this
 * interface (and add the type to {@link StepType}); the registry picks it up automatically.
 */
public interface StepExecutor {

    StepType type();

    /** Called when a step is created/updated. Throw BadRequestException for an invalid configuration. */
    void validate(Map<String, Object> config);

    /** Runs the step with a resolved config. Throw {@link StepExecutionException} to fail the step. */
    StepResult execute(StepContext context) throws StepExecutionException;
}
