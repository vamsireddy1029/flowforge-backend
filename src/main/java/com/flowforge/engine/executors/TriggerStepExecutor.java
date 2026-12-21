package com.flowforge.engine.executors;

import com.flowforge.engine.StepContext;
import com.flowforge.engine.StepExecutor;
import com.flowforge.engine.StepResult;
import com.flowforge.enums.StepType;
import com.flowforge.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * TRIGGER - entry point of the workflow.
 * Config: {"triggerType": "MANUAL"}  (optional, MANUAL is the only supported value: the execute API)
 * Output: {"triggerType", "payload", "triggeredAt"}; payload is the body given to POST /execute.
 */
@Component
public class TriggerStepExecutor implements StepExecutor {

    @Override
    public StepType type() {
        return StepType.TRIGGER;
    }

    @Override
    public void validate(Map<String, Object> config) {
        Object t = config.get("triggerType");
        if (t != null && !"MANUAL".equalsIgnoreCase(String.valueOf(t))) {
            throw new BadRequestException("TRIGGER: only triggerType MANUAL is supported");
        }
    }

    @Override
    public StepResult execute(StepContext ctx) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("triggerType", "MANUAL");
        out.put("payload", ctx.variables().get("trigger"));
        out.put("triggeredAt", LocalDateTime.now().toString());
        return StepResult.of(out);
    }
}
