package com.flowforge.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** With flowforge.kafka.enabled=false, executions run in-process (no broker at all). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:nokafkatest;MODE=MSSQLServer;DB_CLOSE_DELAY=-1",
        "flowforge.kafka.enabled=false"})
@AutoConfigureMockMvc
class NoKafkaFlowTest extends IntegrationTestSupport {

    @Test
    void executionRunsInProcessWithoutKafka() throws Exception {
        Session s = registerAndLogin("nokafka");
        long teamId = createTeam(s, "No kafka team");
        long wf = createWorkflow(s, teamId, "No kafka flow");
        addStep(s, wf, "Start", "TRIGGER", Map.of());
        addStep(s, wf, "Log", "ACTION", Map.of("action", "LOG", "message", "in-process"));
        activate(s, wf);

        long id = data(call(post("/api/workflows/" + wf + "/execute"), s.token(), null)).get("id").asLong();

        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(300)).untilAsserted(() -> {
            JsonNode e = data(call(get("/api/executions/" + id), s.token(), null));
            assertThat(e.get("status").asText()).isEqualTo("COMPLETED");
        });
    }
}
