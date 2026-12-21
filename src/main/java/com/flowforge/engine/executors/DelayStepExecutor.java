package com.flowforge.engine.executors;

import com.flowforge.config.FlowForgeProperties;
import com.flowforge.engine.StepContext;
import com.flowforge.engine.StepExecutionException;
import com.flowforge.engine.StepExecutor;
import com.flowforge.engine.StepResult;
import com.flowforge.enums.StepType;
import com.flowforge.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * DELAY - pauses the workflow.
 * Config: {"duration": 5, "unit": "SECONDS"}  unit = MILLISECONDS | SECONDS | MINUTES (default SECONDS)
 * The total is limited by flowforge.execution.max-delay-seconds.
 */
@Component
@RequiredArgsConstructor
public class DelayStepExecutor implements StepExecutor {

    private final FlowForgeProperties props;

    @Override
    public StepType type() {
        return StepType.DELAY;
    }

    @Override
    public void validate(Map<String, Object> config) {
        long ms = toMillis(config);
        if (ms <= 0) {
            throw new BadRequestException("DELAY: duration must be greater than 0");
        }
        if (ms > props.getExecution().getMaxDelaySeconds() * 1000L) {
            throw new BadRequestException("DELAY: duration exceeds the maximum of "
                    + props.getExecution().getMaxDelaySeconds() + " seconds");
        }
    }

    @Override
    public StepResult execute(StepContext ctx) throws StepExecutionException {
        long ms;
        try {
            ms = toMillis(ctx.config());
        } catch (BadRequestException e) {
            throw new StepExecutionException(e.getMessage());
        }
        if (ms <= 0 || ms > props.getExecution().getMaxDelaySeconds() * 1000L) {
            throw new StepExecutionException("Invalid delay duration");
        }
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StepExecutionException("Delay was interrupted", e);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("delayedMs", ms);
        return StepResult.of(out);
    }

    private long toMillis(Map<String, Object> config) {
        Object d = config.get("duration");
        if (!(d instanceof Number) && !(d instanceof String s && s.matches("\\d+(\\.\\d+)?"))) {
            throw new BadRequestException("DELAY: 'duration' is required and must be a number");
        }
        double amount = d instanceof Number n ? n.doubleValue() : Double.parseDouble((String) d);
        String unit = String.valueOf(config.getOrDefault("unit", "SECONDS")).toUpperCase();
        long factor = switch (unit) {
            case "MILLISECONDS" -> 1L;
            case "SECONDS" -> 1000L;
            case "MINUTES" -> 60_000L;
            default -> throw new BadRequestException("DELAY: unit must be MILLISECONDS, SECONDS or MINUTES");
        };
        return (long) (amount * factor);
    }
}
