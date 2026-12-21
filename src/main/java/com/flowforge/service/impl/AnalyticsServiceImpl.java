package com.flowforge.service.impl;

import com.flowforge.dto.response.*;
import com.flowforge.entity.WorkflowExecution;
import com.flowforge.enums.ExecutionStatus;
import com.flowforge.mapper.ExecutionMapper;
import com.flowforge.redis.CacheNames;
import com.flowforge.repository.*;
import com.flowforge.security.UserPrincipal;
import com.flowforge.service.AccessControlService;
import com.flowforge.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Analytics are computed from SQL Server for the teams the caller can see. The aggregated results are cached in
 * Redis for a short time (and cleared whenever an execution is created or finishes).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnalyticsServiceImpl implements AnalyticsService {

    private final WorkflowRepository workflowRepository;
    private final WorkflowExecutionRepository executionRepository;
    private final ExecutionLogRepository logRepository;
    private final AccessControlService access;
    private final ExecutionMapper executionMapper;

    @Override
    @Cacheable(cacheNames = CacheNames.ANALYTICS, key = "'overview:' + #caller.id")
    public AnalyticsOverviewResponse overview(UserPrincipal caller) {
        List<Long> teams = access.visibleTeamIds(caller);
        Map<ExecutionStatus, Long> counts = new EnumMap<>(ExecutionStatus.class);
        for (Object[] row : executionRepository.countByStatus(teams)) {
            counts.put((ExecutionStatus) row[0], (Long) row[1]);
        }
        long completed = counts.getOrDefault(ExecutionStatus.COMPLETED, 0L);
        long failed = counts.getOrDefault(ExecutionStatus.FAILED, 0L);

        List<Object[]> durations = executionRepository.findRecentDurations(teams, PageRequest.of(0, 1000));
        double avg = durations.stream()
                .mapToLong(r -> Duration.between((LocalDateTime) r[0], (LocalDateTime) r[1]).toMillis())
                .average().orElse(0);

        return AnalyticsOverviewResponse.builder()
                .totalTeams(teams.stream().filter(id -> id > 0).count())
                .totalWorkflows(workflowRepository.countByTeamIdIn(teams))
                .activeWorkflows(workflowRepository.countActive(teams))
                .totalExecutions(counts.values().stream().mapToLong(Long::longValue).sum())
                .pendingExecutions(counts.getOrDefault(ExecutionStatus.PENDING, 0L))
                .runningExecutions(counts.getOrDefault(ExecutionStatus.RUNNING, 0L))
                .completedExecutions(completed).failedExecutions(failed)
                .successRate(rate(completed, failed)).averageDurationMs(Math.round(avg * 10) / 10.0).build();
    }

    @Override
    @Cacheable(cacheNames = CacheNames.ANALYTICS, key = "'workflows:' + #caller.id")
    public List<WorkflowAnalyticsResponse> workflows(UserPrincipal caller) {
        List<Long> teams = access.visibleTeamIds(caller);
        Map<Long, WorkflowAnalyticsResponse> byId = new LinkedHashMap<>();
        for (Object[] w : workflowRepository.findIdAndNameByTeamIds(teams)) { // include workflows never executed
            byId.put((Long) w[0], WorkflowAnalyticsResponse.builder().workflowId((Long) w[0]).workflowName((String) w[1]).build());
        }
        for (Object[] row : executionRepository.countByWorkflowAndStatus(teams)) {
            WorkflowAnalyticsResponse r = byId.get((Long) row[0]);
            if (r == null) {
                continue;
            }
            long count = (Long) row[3];
            r.setTotalExecutions(r.getTotalExecutions() + count);
            if (row[2] == ExecutionStatus.COMPLETED) {
                r.setCompleted(count);
            } else if (row[2] == ExecutionStatus.FAILED) {
                r.setFailed(count);
            }
        }
        byId.values().forEach(r -> r.setSuccessRate(rate(r.getCompleted(), r.getFailed())));
        return new ArrayList<>(byId.values().stream()
                .sorted(Comparator.comparingLong(WorkflowAnalyticsResponse::getTotalExecutions).reversed()).toList());
    }

    @Override
    @Cacheable(cacheNames = CacheNames.ANALYTICS, key = "'executions:' + #caller.id + ':' + #days")
    public List<DailyExecutionStats> executions(UserPrincipal caller, int days) {
        int range = Math.max(1, Math.min(days, 90));
        LocalDate today = LocalDate.now();
        Map<LocalDate, DailyExecutionStats> perDay = new TreeMap<>();
        for (int i = range - 1; i >= 0; i--) { // zero-filled so charts have no gaps
            LocalDate d = today.minusDays(i);
            perDay.put(d, DailyExecutionStats.builder().date(d.toString()).build());
        }
        LocalDateTime since = today.minusDays(range - 1L).atStartOfDay();
        for (Object[] row : executionRepository.findCreatedAtAndStatusSince(access.visibleTeamIds(caller), since)) {
            DailyExecutionStats s = perDay.get(((LocalDateTime) row[0]).toLocalDate());
            if (s == null) {
                continue;
            }
            s.setTotal(s.getTotal() + 1);
            if (row[1] == ExecutionStatus.COMPLETED) {
                s.setCompleted(s.getCompleted() + 1);
            } else if (row[1] == ExecutionStatus.FAILED) {
                s.setFailed(s.getFailed() + 1);
            }
        }
        return new ArrayList<>(perDay.values());
    }

    @Override
    public FailureAnalyticsResponse failures(UserPrincipal caller, Pageable pageable) {
        List<Long> teams = access.visibleTeamIds(caller);
        List<FailureAnalyticsResponse.WorkflowFailureCount> byWorkflow = executionRepository.countFailuresByWorkflow(teams).stream()
                .map(r -> new FailureAnalyticsResponse.WorkflowFailureCount((Long) r[0], (String) r[1], (Long) r[2])).toList();
        List<FailureAnalyticsResponse.StepFailureCount> byStep = logRepository.countFailuresByStep(teams, PageRequest.of(0, 10)).stream()
                .map(r -> new FailureAnalyticsResponse.StepFailureCount((String) r[0], (Long) r[1])).toList();

        org.springframework.data.jpa.domain.Specification<WorkflowExecution> spec = (root, q, cb) -> cb.and(
                root.get("workflow").get("team").get("id").in(teams), cb.equal(root.get("status"), ExecutionStatus.FAILED));
        Pageable sorted = pageable.getSort().isSorted() ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt"));
        return FailureAnalyticsResponse.builder()
                .totalFailures(byWorkflow.stream().mapToLong(FailureAnalyticsResponse.WorkflowFailureCount::getFailures).sum())
                .topFailingSteps(byStep).failuresByWorkflow(byWorkflow)
                .recentFailures(PageResponse.of(executionRepository.findAll(spec, sorted), executionMapper::toResponse)).build();
    }

    private static double rate(long completed, long failed) {
        long finished = completed + failed;
        return finished == 0 ? 0 : Math.round(completed * 1000.0 / finished) / 10.0;
    }
}
