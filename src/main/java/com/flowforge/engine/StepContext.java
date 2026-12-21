package com.flowforge.engine;

import java.util.Map;

/**
 * @param executionId execution being processed
 * @param config      the step configuration with all {{templates}} already resolved
 * @param variables   shared run state: trigger, steps, vars, workflow, execution
 */
public record StepContext(Long executionId, Map<String, Object> config, Map<String, Object> variables) {}
