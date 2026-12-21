package com.flowforge.redis;

import com.flowforge.dto.response.WorkflowResponse;
import com.flowforge.dto.response.WorkflowStepResponse;
import com.flowforge.enums.StepType;
import com.flowforge.enums.WorkflowStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The JSON serializer used for Redis values must round-trip our cached DTOs (types, dates, maps, lists). */
class RedisSerializationTest {

    private final org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer serializer = new RedisConfig().redisValueSerializer();

    @Test
    void workflowResponseRoundTrips() {
        WorkflowResponse in = WorkflowResponse.builder().id(1L).name("n").status(WorkflowStatus.ACTIVE).teamId(2L)
                .createdAt(LocalDateTime.of(2026, 1, 2, 3, 4, 5)).build();
        Object out = serializer.deserialize(serializer.serialize(in));
        assertThat(out).isInstanceOf(WorkflowResponse.class).usingRecursiveComparison().isEqualTo(in);
    }

    @Test
    @SuppressWarnings("unchecked")
    void stepListRoundTripsWithNestedConfiguration() {
        List<WorkflowStepResponse> in = new ArrayList<>(List.of(WorkflowStepResponse.builder().id(5L).stepType(StepType.HTTP_REQUEST)
                .configuration(Map.of("url", "http://x", "headers", Map.of("a", "b"))).build()));
        List<WorkflowStepResponse> out = (List<WorkflowStepResponse>) serializer.deserialize(serializer.serialize(in));
        assertThat(out).hasSize(1);
        assertThat(out.get(0).getStepType()).isEqualTo(StepType.HTTP_REQUEST);
        assertThat(out.get(0).getConfiguration()).containsEntry("url", "http://x");
    }
}
