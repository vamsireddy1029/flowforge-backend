package com.flowforge.engine;

import com.flowforge.enums.StepType;
import com.flowforge.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class StepExecutorRegistry {

    private final Map<StepType, StepExecutor> executors = new EnumMap<>(StepType.class);

    public StepExecutorRegistry(List<StepExecutor> all) {
        all.forEach(e -> executors.put(e.type(), e));
    }

    public StepExecutor get(StepType type) {
        StepExecutor executor = executors.get(type);
        if (executor == null) {
            throw new BadRequestException("Unsupported step type: " + type);
        }
        return executor;
    }

    public void validate(StepType type, Map<String, Object> config) {
        get(type).validate(config == null ? Map.of() : config);
    }
}
