package com.flowforge.engine.executors;

import com.flowforge.engine.StepContext;
import com.flowforge.engine.StepExecutionException;
import com.flowforge.engine.StepExecutor;
import com.flowforge.engine.StepResult;
import com.flowforge.enums.StepType;
import com.flowforge.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * ACTION - built-in internal actions (no external integrations).
 * Config: {"action": "LOG" | "SET_VARIABLE" | "FAIL", ...}
 *   LOG           {"action":"LOG","message":"Hello {{trigger.name}}","level":"INFO|WARN|ERROR"} writes to the application log
 *   SET_VARIABLE  {"action":"SET_VARIABLE","name":"total","value":"{{steps.Fetch.body.id}}"} -> usable later as {{vars.total}}
 *   FAIL          {"action":"FAIL","message":"Stop here"} fails the step on purpose (handy to test failures and retries)
 */
@Slf4j
@Component
public class ActionStepExecutor implements StepExecutor {

    private static final Set<String> ACTIONS = Set.of("LOG", "SET_VARIABLE", "FAIL");

    @Override
    public StepType type() {
        return StepType.ACTION;
    }

    @Override
    public void validate(Map<String, Object> config) {
        String action = action(config);
        if (!ACTIONS.contains(action)) {
            throw new BadRequestException("ACTION: 'action' must be one of " + ACTIONS);
        }
        if (action.equals("SET_VARIABLE")) {
            if (!(config.get("name") instanceof String n) || n.isBlank()) {
                throw new BadRequestException("ACTION SET_VARIABLE: 'name' is required");
            }
            if (!config.containsKey("value")) {
                throw new BadRequestException("ACTION SET_VARIABLE: 'value' is required");
            }
        }
        if (action.equals("LOG") && !config.containsKey("message")) {
            throw new BadRequestException("ACTION LOG: 'message' is required");
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public StepResult execute(StepContext ctx) throws StepExecutionException {
        Map<String, Object> c = ctx.config();
        Map<String, Object> out = new LinkedHashMap<>();
        String action;
        try {
            action = action(c);
        } catch (BadRequestException e) {
            throw new StepExecutionException(e.getMessage());
        }
        switch (action) {
            case "LOG" -> {
                String message = String.valueOf(c.get("message"));
                switch (String.valueOf(c.getOrDefault("level", "INFO")).toUpperCase()) {
                    case "ERROR" -> log.error("[execution {}] {}", ctx.executionId(), message);
                    case "WARN" -> log.warn("[execution {}] {}", ctx.executionId(), message);
                    default -> log.info("[execution {}] {}", ctx.executionId(), message);
                }
                out.put("logged", message);
            }
            case "SET_VARIABLE" -> {
                String name = String.valueOf(c.get("name"));
                ((Map<String, Object>) ctx.variables().get("vars")).put(name, c.get("value"));
                out.put("name", name);
                out.put("value", c.get("value"));
            }
            case "FAIL" -> throw new StepExecutionException(String.valueOf(c.getOrDefault("message", "Action FAIL was executed")));
            default -> throw new StepExecutionException("Unknown action: " + action);
        }
        return StepResult.of(out);
    }

    private String action(Map<String, Object> config) {
        Object a = config.get("action");
        if (a == null) {
            throw new BadRequestException("ACTION: 'action' is required (" + ACTIONS + ")");
        }
        return String.valueOf(a).toUpperCase();
    }
}
