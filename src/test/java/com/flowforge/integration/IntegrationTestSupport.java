package com.flowforge.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Small helpers to drive the real REST API with MockMvc. */
abstract class IntegrationTestSupport {

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper mapper;

    protected record Session(Long userId, String email, String token) {}

    protected MvcResult call(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        }
        return mvc.perform(req).andReturn();
    }

    protected JsonNode data(MvcResult r) throws Exception {
        return mapper.readTree(r.getResponse().getContentAsString()).get("data");
    }

    protected Session registerAndLogin(String prefix) throws Exception {
        String email = prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.com";
        call(post("/api/auth/register"), null, Map.of("name", prefix, "email", email, "password", "Password@123"));
        return login(email, "Password@123");
    }

    protected Session login(String email, String password) throws Exception {
        JsonNode d = data(call(post("/api/auth/login"), null, Map.of("email", email, "password", password)));
        return new Session(d.get("user").get("id").asLong(), email, d.get("accessToken").asText());
    }

    protected long createTeam(Session owner, String name) throws Exception {
        return data(call(post("/api/teams"), owner.token(), Map.of("name", name))).get("id").asLong();
    }

    protected long createWorkflow(Session s, long teamId, String name) throws Exception {
        return data(call(post("/api/workflows"), s.token(), Map.of("name", name, "teamId", teamId))).get("id").asLong();
    }

    protected JsonNode addStep(Session s, long workflowId, String name, String type, Map<String, Object> config) throws Exception {
        MvcResult r = call(post("/api/workflows/" + workflowId + "/steps"), s.token(),
                Map.of("stepName", name, "stepType", type, "configuration", config));
        if (r.getResponse().getStatus() != 201) {
            throw new AssertionError("add step failed: " + r.getResponse().getContentAsString());
        }
        return data(r);
    }

    protected void activate(Session s, long workflowId) throws Exception {
        MvcResult r = call(patch("/api/workflows/" + workflowId + "/status"), s.token(), Map.of("status", "ACTIVE"));
        if (r.getResponse().getStatus() != 200) {
            throw new AssertionError("activate failed: " + r.getResponse().getContentAsString());
        }
    }
}
