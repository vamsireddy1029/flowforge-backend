package com.flowforge.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * End-to-end Kafka flow against an in-JVM broker (no Docker needed):
 * API -> execution row + outbox -> after-commit publish -> topic -> @KafkaListener -> engine -> COMPLETED.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:kafkatest;MODE=MSSQLServer;DB_CLOSE_DELAY=-1",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.admin.auto-create=true",
        "flowforge.kafka.listener-auto-startup=true",
        "flowforge.kafka.consumer-concurrency=1",
        "flowforge.kafka.partitions=1"})
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = {"workflow-execution", "workflow-execution.DLT"})
class EmbeddedKafkaFlowTest extends IntegrationTestSupport {

    @Test
    void executionTravelsThroughKafkaAndIsProcessedByTheConsumer() throws Exception {
        Session s = registerAndLogin("kafka");
        long teamId = createTeam(s, "Kafka team");
        long wf = createWorkflow(s, teamId, "Kafka flow");
        addStep(s, wf, "Start", "TRIGGER", Map.of());
        addStep(s, wf, "Pause", "DELAY", Map.of("duration", 50, "unit", "MILLISECONDS"));
        addStep(s, wf, "Log", "ACTION", Map.of("action", "LOG", "message", "from kafka consumer"));
        activate(s, wf);

        long id = data(call(post("/api/workflows/" + wf + "/execute"), s.token(), null)).get("id").asLong();

        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(300)).untilAsserted(() -> {
            JsonNode e = data(call(get("/api/executions/" + id), s.token(), null));
            assertThat(e.get("status").asText()).isEqualTo("COMPLETED");
        });
        JsonNode logs = data(call(get("/api/executions/" + id + "/logs"), s.token(), null)).get("content");
        assertThat(logs).hasSize(3);
        assertThat(logs).extracting(n -> n.get("status").asText()).containsOnly("SUCCESS");
    }

    @Test
    void failingWorkflowEndsFailedThroughKafkaToo() throws Exception {
        Session s = registerAndLogin("kafkafail");
        long teamId = createTeam(s, "Kafka fail team");
        long wf = createWorkflow(s, teamId, "Kafka fail flow");
        addStep(s, wf, "Boom", "ACTION", Map.of("action", "FAIL", "message", "expected failure"));
        activate(s, wf);

        long id = data(call(post("/api/workflows/" + wf + "/execute"), s.token(), null)).get("id").asLong();

        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(300)).untilAsserted(() ->
                assertThat(data(call(get("/api/executions/" + id), s.token(), null)).get("status").asText()).isEqualTo("FAILED"));
    }
}
