package com.flowforge.engine;

import com.flowforge.config.FlowForgeProperties;
import com.flowforge.engine.executors.*;
import com.flowforge.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StepExecutorsTest {

    private final FlowForgeProperties props = new FlowForgeProperties();
    private final ConditionStepExecutor condition = new ConditionStepExecutor();
    private final DelayStepExecutor delay = new DelayStepExecutor(props);
    private final ActionStepExecutor action = new ActionStepExecutor();

    private StepContext ctx(Map<String, Object> config) {
        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("vars", new LinkedHashMap<String, Object>());
        return new StepContext(1L, config, vars);
    }

    @Test
    void conditionComparesNumbersNumerically() throws Exception {
        assertThat(condition.execute(ctx(Map.of("left", 10, "operator", "GREATER_THAN", "right", "9"))).stopWorkflow()).isFalse();
        assertThat(condition.execute(ctx(Map.of("left", "200", "operator", "EQUALS", "right", 200))).stopWorkflow()).isFalse();
    }

    @Test
    void falseConditionStopsOrFailsDependingOnOnFalse() throws Exception {
        StepResult stop = condition.execute(ctx(Map.of("left", "a", "operator", "EQUALS", "right", "b")));
        assertThat(stop.stopWorkflow()).isTrue();
        assertThatThrownBy(() -> condition.execute(ctx(Map.of("left", "a", "operator", "EQUALS", "right", "b", "onFalse", "FAIL"))))
                .isInstanceOf(StepExecutionException.class);
    }

    @Test
    void conditionValidationRejectsUnknownOperator() {
        assertThatThrownBy(() -> condition.validate(Map.of("left", "a", "operator", "SOUNDS_LIKE", "right", "b")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void delaySleepsAndRespectsMaximum() throws Exception {
        StepResult r = delay.execute(ctx(Map.of("duration", 20, "unit", "MILLISECONDS")));
        assertThat(r.output().get("delayedMs")).isEqualTo(20L);
        assertThatThrownBy(() -> delay.validate(Map.of("duration", 10, "unit", "MINUTES"))).isInstanceOf(BadRequestException.class);
    }

    @Test
    void actionSetVariableStoresValueAndFailActionFails() throws Exception {
        StepContext c = ctx(Map.of("action", "SET_VARIABLE", "name", "x", "value", 5));
        action.execute(c);
        assertThat(((Map<?, ?>) c.variables().get("vars")).get("x")).isEqualTo(5);
        assertThatThrownBy(() -> action.execute(ctx(Map.of("action", "FAIL", "message", "boom"))))
                .isInstanceOf(StepExecutionException.class).hasMessage("boom");
    }

    @Test
    void httpExecutorBlocksPrivateAddressesByDefault() {
        HttpRequestStepExecutor http = new HttpRequestStepExecutor(props); // allow-private-addresses=false
        assertThatThrownBy(() -> http.execute(ctx(Map.of("method", "GET", "url", "http://127.0.0.1:9/x"))))
                .isInstanceOf(StepExecutionException.class).hasMessageContaining("blocked");
        assertThatThrownBy(() -> http.validate(Map.of("url", "ftp://example.com"))).isInstanceOf(BadRequestException.class);
    }
}
