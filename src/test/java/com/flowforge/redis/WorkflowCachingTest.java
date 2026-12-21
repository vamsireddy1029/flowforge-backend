package com.flowforge.redis;

import com.flowforge.entity.Team;
import com.flowforge.entity.Workflow;
import com.flowforge.enums.WorkflowStatus;
import com.flowforge.mapper.JsonHelper;
import com.flowforge.mapper.WorkflowMapper;
import com.flowforge.repository.WorkflowRepository;
import com.flowforge.repository.WorkflowStepRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Proves the @Cacheable behaviour of WorkflowCache with an in-memory cache manager (no Redis needed). */
@SpringJUnitConfig(WorkflowCachingTest.Config.class)
class WorkflowCachingTest {

    @Configuration
    @EnableCaching
    static class Config {
        @Bean CacheManager cacheManager() { return new ConcurrentMapCacheManager(CacheNames.WORKFLOWS, CacheNames.WORKFLOW_STEPS); }
        @Bean JsonHelper jsonHelper() { return new JsonHelper(); }
        @Bean WorkflowMapper workflowMapper(JsonHelper j) { return new WorkflowMapper(j); }
        @Bean WorkflowCache workflowCache(WorkflowRepository w, WorkflowStepRepository s, WorkflowMapper m) { return new WorkflowCache(w, s, m); }
    }

    @MockitoBean WorkflowRepository workflowRepository;
    @MockitoBean WorkflowStepRepository stepRepository;
    @Autowired WorkflowCache workflowCache;
    @Autowired CacheManager cacheManager;

    @Test
    void secondReadIsServedFromCacheAndEvictionForcesReload() {
        Workflow w = Workflow.builder().id(3L).name("wf").status(WorkflowStatus.DRAFT).team(Team.builder().id(1L).name("t").build()).build();
        when(workflowRepository.findById(3L)).thenReturn(Optional.of(w));

        workflowCache.getWorkflow(3L);
        workflowCache.getWorkflow(3L);
        verify(workflowRepository, times(1)).findById(3L);
        assertThat(cacheManager.getCache(CacheNames.WORKFLOWS).get(3L)).isNotNull();

        cacheManager.getCache(CacheNames.WORKFLOWS).evict(3L); // what @CacheEvict does after a modification
        workflowCache.getWorkflow(3L);
        verify(workflowRepository, times(2)).findById(3L);
    }

    @Test
    void stepsAreCachedPerWorkflow() {
        when(stepRepository.findByWorkflowIdOrderByStepOrderAscIdAsc(4L)).thenReturn(java.util.List.of());
        workflowCache.getSteps(4L);
        workflowCache.getSteps(4L);
        verify(stepRepository, times(1)).findByWorkflowIdOrderByStepOrderAscIdAsc(4L);
    }
}
