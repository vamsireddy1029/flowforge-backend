package com.flowforge.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.flowforge.kafka.KafkaProducerService;
import com.flowforge.kafka.WorkflowExecutionEvent;
import com.flowforge.redis.RedisCacheService;
import com.flowforge.repository.OutboxEventRepository;
import com.flowforge.service.impl.WorkflowExecutionProcessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/**
 * Full Spring context + H2 + MockMvc. Kafka and Redis are replaced by mocks, so no infrastructure is needed.
 * The Kafka consumer is simulated by handing the event to the same processor the real listener calls
 * (the real broker round trip is covered by EmbeddedKafkaFlowTest).
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:apitest;MODE=MSSQLServer;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class ApiIntegrationTest extends IntegrationTestSupport {

    @MockitoBean KafkaProducerService kafkaProducerService;
    @MockitoBean RedisCacheService redisCacheService;
    @Autowired WorkflowExecutionProcessor processor;
    @Autowired OutboxEventRepository outboxRepository;

    @BeforeEach
    void redisLockAlwaysGranted() {
        when(redisCacheService.tryLock(anyString(), any(Duration.class))).thenReturn(true);
    }

    @Test
    void registrationLoginAndJwtAuthentication() throws Exception {
        String email = "jane-" + System.nanoTime() + "@test.com";
        Map<String, String> body = Map.of("name", "Jane", "email", email, "password", "Password@123");

        MvcResult created = call(post("/api/auth/register"), null, body);
        assertThat(created.getResponse().getStatus()).isEqualTo(201);
        assertThat(created.getResponse().getContentAsString()).doesNotContain("password");
        assertThat(call(post("/api/auth/register"), null, body).getResponse().getStatus()).isEqualTo(400); // duplicate
        assertThat(call(post("/api/auth/register"), null, Map.of("name", "x", "email", "bad", "password", "1"))
                .getResponse().getStatus()).isEqualTo(400);                                                  // validation

        assertThat(call(post("/api/auth/login"), null, Map.of("email", email, "password", "wrong")).getResponse().getStatus()).isEqualTo(401);
        Session s = login(email, "Password@123");

        assertThat(call(get("/api/auth/me"), null, null).getResponse().getStatus()).isEqualTo(401);
        assertThat(call(get("/api/auth/me"), s.token() + "tampered", null).getResponse().getStatus()).isEqualTo(401);
        MvcResult me = call(get("/api/auth/me"), s.token(), null);
        assertThat(me.getResponse().getStatus()).isEqualTo(200);
        assertThat(data(me).get("email").asText()).isEqualTo(email);
        assertThat(data(me).get("role").asText()).isEqualTo("USER");
    }

    @Test
    void refreshTokenIsRotatedAndCannotBeReused() throws Exception {
        String email = "refresh-" + System.nanoTime() + "@test.com";
        call(post("/api/auth/register"), null, Map.of("name", "R", "email", email, "password", "Password@123"));
        String refresh = data(call(post("/api/auth/login"), null, Map.of("email", email, "password", "Password@123"))).get("refreshToken").asText();

        MvcResult first = call(post("/api/auth/refresh"), null, Map.of("refreshToken", refresh));
        assertThat(first.getResponse().getStatus()).isEqualTo(200);
        assertThat(data(first).get("refreshToken").asText()).isNotEqualTo(refresh);
        assertThat(call(post("/api/auth/refresh"), null, Map.of("refreshToken", refresh)).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void swaggerIsPublicAndRoleBasedAccessWorks() throws Exception {
        assertThat(call(get("/v3/api-docs"), null, null).getResponse().getStatus()).isEqualTo(200);
        assertThat(call(get("/swagger-ui/index.html"), null, null).getResponse().getStatus()).isEqualTo(200);

        Session user = registerAndLogin("plain");
        assertThat(call(get("/api/users"), user.token(), null).getResponse().getStatus()).isEqualTo(403);
        Session admin = login("admin@test.local", "Admin@12345");
        assertThat(call(get("/api/users"), admin.token(), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(call(get("/api/users/" + admin.userId()), user.token(), null).getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void teamMembershipControlsAccessToWorkflowsAndExecutions() throws Exception {
        Session alice = registerAndLogin("alice");
        Session bob = registerAndLogin("bob");
        long teamId = createTeam(alice, "Alice team");
        long workflowId = createWorkflow(alice, teamId, "Private flow");
        addStep(alice, workflowId, "Log", "ACTION", Map.of("action", "LOG", "message", "hi"));
        activate(alice, workflowId);

        // bob is not a member
        assertThat(call(get("/api/workflows/" + workflowId), bob.token(), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(call(get("/api/workflows/" + workflowId + "/steps"), bob.token(), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(call(post("/api/workflows/" + workflowId + "/execute"), bob.token(), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(call(post("/api/workflows"), bob.token(), Map.of("name", "x", "teamId", teamId)).getResponse().getStatus()).isEqualTo(403);
        assertThat(data(call(get("/api/workflows"), bob.token(), null)).get("content")).isEmpty();

        long executionId = data(call(post("/api/workflows/" + workflowId + "/execute"), alice.token(), null)).get("id").asLong();
        assertThat(call(get("/api/executions/" + executionId), bob.token(), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(call(get("/api/executions/" + executionId + "/logs"), bob.token(), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(data(call(get("/api/executions"), bob.token(), null)).get("content")).isEmpty();

        // alice adds bob -> bob can read, but a plain MEMBER cannot manage the team
        MvcResult added = call(post("/api/teams/" + teamId + "/members"), alice.token(), Map.of("userId", bob.userId()));
        assertThat(added.getResponse().getStatus()).isEqualTo(201);
        assertThat(call(post("/api/teams/" + teamId + "/members"), alice.token(), Map.of("userId", bob.userId())).getResponse().getStatus()).isEqualTo(400);
        assertThat(call(get("/api/workflows/" + workflowId), bob.token(), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(data(call(get("/api/workflows"), bob.token(), null)).get("content")).hasSize(1);
        assertThat(call(post("/api/teams/" + teamId + "/members"), bob.token(), Map.of("userId", alice.userId())).getResponse().getStatus()).isEqualTo(403);
        assertThat(call(delete("/api/workflows/" + workflowId), bob.token(), null).getResponse().getStatus()).isEqualTo(403); // not creator/manager

        assertThat(call(delete("/api/teams/" + teamId + "/members/" + bob.userId()), alice.token(), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(call(get("/api/workflows/" + workflowId), bob.token(), null).getResponse().getStatus()).isEqualTo(403);
        assertThat(call(delete("/api/teams/" + teamId + "/members/" + alice.userId()), alice.token(), null).getResponse().getStatus()).isEqualTo(400); // owner
    }

    @Test
    void workflowAndStepCrudWithReorderAndValidation() throws Exception {
        Session s = registerAndLogin("crud");
        long teamId = createTeam(s, "CRUD team");
        long wf = createWorkflow(s, teamId, "Flow");

        assertThat(call(patch("/api/workflows/" + wf + "/status"), s.token(), Map.of("status", "ACTIVE")).getResponse().getStatus())
                .isEqualTo(400); // no steps yet

        long action = addStep(s, wf, "Log", "ACTION", Map.of("action", "LOG", "message", "x")).get("id").asLong();
        long trigger = addStep(s, wf, "Start", "TRIGGER", Map.of()).get("id").asLong(); // trigger is inserted first
        long delay = addStep(s, wf, "Wait", "DELAY", Map.of("duration", 10, "unit", "MILLISECONDS")).get("id").asLong();

        JsonNode steps = data(call(get("/api/workflows/" + wf + "/steps"), s.token(), null));
        assertThat(steps).extracting(n -> n.get("id").asLong()).containsExactly(trigger, action, delay);
        assertThat(steps).extracting(n -> n.get("stepOrder").asInt()).containsExactly(1, 2, 3);

        // invalid configuration / layout
        assertThat(call(post("/api/workflows/" + wf + "/steps"), s.token(), Map.of("stepName", "bad", "stepType", "HTTP_REQUEST",
                "configuration", Map.of("method", "GET"))).getResponse().getStatus()).isEqualTo(400);
        assertThat(call(post("/api/workflows/" + wf + "/steps"), s.token(), Map.of("stepName", "t2", "stepType", "TRIGGER",
                "configuration", Map.of())).getResponse().getStatus()).isEqualTo(400);
        assertThat(call(put("/api/workflows/" + wf + "/steps/reorder"), s.token(), Map.of("stepIds", List.of(action, trigger, delay)))
                .getResponse().getStatus()).isEqualTo(400); // trigger must stay first
        assertThat(call(put("/api/workflows/" + wf + "/steps/reorder"), s.token(), Map.of("stepIds", List.of(trigger, delay)))
                .getResponse().getStatus()).isEqualTo(400); // must list all steps

        MvcResult reordered = call(put("/api/workflows/" + wf + "/steps/reorder"), s.token(), Map.of("stepIds", List.of(trigger, delay, action)));
        assertThat(reordered.getResponse().getStatus()).isEqualTo(200);
        assertThat(data(call(get("/api/workflows/" + wf + "/steps"), s.token(), null))).extracting(n -> n.get("id").asLong())
                .containsExactly(trigger, delay, action); // cache was invalidated by the reorder

        assertThat(call(put("/api/workflows/" + wf + "/steps/" + action), s.token(), Map.of("stepName", "Log renamed", "stepType", "ACTION",
                "configuration", Map.of("action", "LOG", "message", "y"))).getResponse().getStatus()).isEqualTo(200);
        assertThat(data(call(get("/api/workflows/" + wf + "/steps/" + action), s.token(), null)).get("stepName").asText()).isEqualTo("Log renamed");

        assertThat(call(delete("/api/workflows/" + wf + "/steps/" + delay), s.token(), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(data(call(get("/api/workflows/" + wf + "/steps"), s.token(), null))).hasSize(2);
        assertThat(data(call(get("/api/workflows/" + wf + "/steps"), s.token(), null)).get(1).get("stepOrder").asInt()).isEqualTo(2);

        assertThat(data(call(put("/api/workflows/" + wf), s.token(), Map.of("name", "Renamed", "description", "d"))).get("name").asText()).isEqualTo("Renamed");
        assertThat(data(call(get("/api/workflows/" + wf), s.token(), null)).get("name").asText()).isEqualTo("Renamed");
        assertThat(data(call(get("/api/workflows?search=renam&teamId=" + teamId), s.token(), null)).get("totalElements").asInt()).isEqualTo(1);
        assertThat(call(get("/api/workflows?sort=nonsense,asc"), s.token(), null).getResponse().getStatus()).isEqualTo(400);

        assertThat(call(delete("/api/workflows/" + wf), s.token(), null).getResponse().getStatus()).isEqualTo(200);
        assertThat(call(get("/api/workflows/" + wf), s.token(), null).getResponse().getStatus()).isEqualTo(404);
    }

    @Test
    void executionIsQueuedThroughOutboxThenProcessedAndLogged() throws Exception {
        Session s = registerAndLogin("runner");
        long teamId = createTeam(s, "Run team");
        long wf = createWorkflow(s, teamId, "Run flow");

        assertThat(call(post("/api/workflows/" + wf + "/execute"), s.token(), null).getResponse().getStatus()).isEqualTo(400); // DRAFT
        addStep(s, wf, "Start", "TRIGGER", Map.of());
        addStep(s, wf, "Remember", "ACTION", Map.of("action", "SET_VARIABLE", "name", "who", "value", "{{trigger.name}}"));
        addStep(s, wf, "Check", "CONDITION", Map.of("left", "{{vars.who}}", "operator", "EQUALS", "right", "Ada", "onFalse", "FAIL"));
        activate(s, wf);

        MvcResult exec = call(post("/api/workflows/" + wf + "/execute"), s.token(), Map.of("payload", Map.of("name", "Ada")));
        assertThat(exec.getResponse().getStatus()).isEqualTo(202);
        long id = data(exec).get("id").asLong();
        assertThat(data(exec).get("status").asText()).isEqualTo("PENDING");

        // event is stored in the outbox in the same transaction and published to Kafka after commit
        assertThat(outboxRepository.findAll()).anyMatch(o -> o.getMessageKey().equals(String.valueOf(id)));
        verify(kafkaProducerService, timeout(5000)).sendAndWait(argThat(e -> e.getExecutionId() == id && e.getAttempt() == 0));

        WorkflowExecutionEvent event = WorkflowExecutionEvent.builder().executionId(id).workflowId(wf).attempt(0).build();
        processor.process(event);
        processor.process(event); // duplicate delivery is ignored

        JsonNode done = data(call(get("/api/executions/" + id), s.token(), null));
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(done.get("startedAt")).isNotNull();
        assertThat(done.get("completedAt")).isNotNull();
        JsonNode logs = data(call(get("/api/executions/" + id + "/logs"), s.token(), null)).get("content");
        assertThat(logs).hasSize(3); // not 6: the duplicate did not run again
        assertThat(logs).extracting(n -> n.get("status").asText()).containsOnly("SUCCESS");
        assertThat(logs.get(1).get("outputData").get("value").asText()).isEqualTo("Ada");

        assertThat(call(post("/api/executions/" + id + "/retry"), s.token(), null).getResponse().getStatus()).isEqualTo(400); // not FAILED
        assertThat(data(call(get("/api/workflows/" + wf + "/executions"), s.token(), null)).get("totalElements").asInt()).isEqualTo(1);
        assertThat(data(call(get("/api/executions?status=COMPLETED"), s.token(), null)).get("content")).hasSize(1);
        assertThat(data(call(get("/api/analytics/overview"), s.token(), null)).get("completedExecutions").asInt()).isEqualTo(1);
        assertThat(data(call(get("/api/analytics/workflows"), s.token(), null)).get(0).get("successRate").asDouble()).isEqualTo(100.0);
        assertThat(data(call(get("/api/analytics/executions?days=3"), s.token(), null))).hasSize(3);
    }

    @Test
    void failedExecutionIsRecordedAndCanBeRetried() throws Exception {
        Session s = registerAndLogin("failing");
        long teamId = createTeam(s, "Fail team");
        long wf = createWorkflow(s, teamId, "Fail flow");
        addStep(s, wf, "Start", "TRIGGER", Map.of());
        addStep(s, wf, "Explode", "ACTION", Map.of("action", "FAIL", "message", "kaboom"));
        addStep(s, wf, "Never", "ACTION", Map.of("action", "LOG", "message", "unreachable"));
        activate(s, wf);

        long id = data(call(post("/api/workflows/" + wf + "/execute"), s.token(), null)).get("id").asLong();
        processor.process(WorkflowExecutionEvent.builder().executionId(id).attempt(0).build());

        JsonNode failed = data(call(get("/api/executions/" + id), s.token(), null));
        assertThat(failed.get("status").asText()).isEqualTo("FAILED");
        assertThat(failed.get("errorMessage").asText()).contains("Explode").contains("kaboom");
        JsonNode logs = data(call(get("/api/executions/" + id + "/logs"), s.token(), null)).get("content");
        assertThat(logs).extracting(n -> n.get("status").asText()).containsExactly("SUCCESS", "FAILED", "SKIPPED");

        // retry: FAILED -> PENDING, retryCount 1, new event with attempt 1
        MvcResult retry = call(post("/api/executions/" + id + "/retry"), s.token(), null);
        assertThat(retry.getResponse().getStatus()).isEqualTo(202);
        assertThat(data(retry).get("status").asText()).isEqualTo("PENDING");
        assertThat(data(retry).get("retryCount").asInt()).isEqualTo(1);
        verify(kafkaProducerService, timeout(5000)).sendAndWait(argThat(e -> e.getExecutionId() == id && e.getAttempt() == 1));
        assertThat(call(post("/api/executions/" + id + "/retry"), s.token(), null).getResponse().getStatus()).isEqualTo(400); // already PENDING

        processor.process(WorkflowExecutionEvent.builder().executionId(id).attempt(0).build()); // stale event: ignored
        assertThat(data(call(get("/api/executions/" + id), s.token(), null)).get("status").asText()).isEqualTo("PENDING");
        processor.process(WorkflowExecutionEvent.builder().executionId(id).attempt(1).build());
        assertThat(data(call(get("/api/executions/" + id), s.token(), null)).get("status").asText()).isEqualTo("FAILED");

        JsonNode failures = data(call(get("/api/analytics/failures"), s.token(), null));
        assertThat(failures.get("totalFailures").asInt()).isEqualTo(1);
        assertThat(failures.get("topFailingSteps").get(0).get("stepName").asText()).isEqualTo("Explode");
        assertThat(failures.get("recentFailures").get("content")).hasSize(1);
    }
}
