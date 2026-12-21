package com.flowforge.repository;

import com.flowforge.entity.WorkflowExecution;
import com.flowforge.enums.ExecutionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WorkflowExecutionRepository extends JpaRepository<WorkflowExecution, Long>,
        JpaSpecificationExecutor<WorkflowExecution> {

    @Override
    @EntityGraph(attributePaths = {"workflow", "workflow.team", "triggeredBy"})
    Optional<WorkflowExecution> findById(Long id);

    @Override
    @EntityGraph(attributePaths = {"workflow", "triggeredBy"})
    Page<WorkflowExecution> findAll(Specification<WorkflowExecution> spec, Pageable pageable);

    /** Atomically moves a FAILED execution back to PENDING for another attempt. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("update WorkflowExecution e set e.status = com.flowforge.enums.ExecutionStatus.PENDING, e.retryCount = e.retryCount + 1, " +
            "e.errorMessage = null, e.startedAt = null, e.completedAt = null " +
            "where e.id = :id and e.status = com.flowforge.enums.ExecutionStatus.FAILED and e.retryCount < :max")
    int reopenForRetry(@Param("id") Long id, @Param("max") int max);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("update WorkflowExecution e set e.status = com.flowforge.enums.ExecutionStatus.FAILED, e.completedAt = :now, e.errorMessage = :message " +
            "where e.id = :id and e.status = com.flowforge.enums.ExecutionStatus.RUNNING")
    int markFailed(@Param("id") Long id, @Param("now") LocalDateTime now, @Param("message") String message);

    @Query("select e.id from WorkflowExecution e where e.status = com.flowforge.enums.ExecutionStatus.RUNNING and e.startedAt < :before")
    List<Long> findStaleRunningIds(@Param("before") LocalDateTime before);

    /**
     * Atomic claim used by the Kafka consumer. Returns 1 only for the single consumer that moves the
     * execution from PENDING to RUNNING for this attempt, which makes processing idempotent.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("update WorkflowExecution e set e.status = com.flowforge.enums.ExecutionStatus.RUNNING, e.startedAt = :now " +
            "where e.id = :id and e.status = com.flowforge.enums.ExecutionStatus.PENDING and e.retryCount = :attempt")
    int claim(@Param("id") Long id, @Param("attempt") int attempt, @Param("now") LocalDateTime now);

    @Query("select e.status, count(e) from WorkflowExecution e where e.workflow.team.id in :teamIds group by e.status")
    List<Object[]> countByStatus(@Param("teamIds") Collection<Long> teamIds);

    @Query("select w.id, w.name, e.status, count(e) from WorkflowExecution e join e.workflow w " +
            "where w.team.id in :teamIds group by w.id, w.name, e.status")
    List<Object[]> countByWorkflowAndStatus(@Param("teamIds") Collection<Long> teamIds);

    @Query("select e.createdAt, e.status from WorkflowExecution e " +
            "where e.workflow.team.id in :teamIds and e.createdAt >= :since")
    List<Object[]> findCreatedAtAndStatusSince(@Param("teamIds") Collection<Long> teamIds, @Param("since") LocalDateTime since);

    @Query("select e.startedAt, e.completedAt from WorkflowExecution e where e.workflow.team.id in :teamIds " +
            "and e.status in (com.flowforge.enums.ExecutionStatus.COMPLETED, com.flowforge.enums.ExecutionStatus.FAILED) " +
            "and e.startedAt is not null and e.completedAt is not null order by e.completedAt desc")
    List<Object[]> findRecentDurations(@Param("teamIds") Collection<Long> teamIds, Pageable pageable);

    @Query("select w.id, w.name, count(e) from WorkflowExecution e join e.workflow w " +
            "where w.team.id in :teamIds and e.status = com.flowforge.enums.ExecutionStatus.FAILED " +
            "group by w.id, w.name order by count(e) desc")
    List<Object[]> countFailuresByWorkflow(@Param("teamIds") Collection<Long> teamIds);

    @Modifying
    @Transactional
    @Query("delete from WorkflowExecution e where e.workflow.id = :workflowId")
    void deleteByWorkflowId(@Param("workflowId") Long workflowId);

    @Modifying
    @Transactional
    @Query("update WorkflowExecution e set e.triggeredBy = null where e.triggeredBy.id = :userId")
    void clearTriggeredBy(@Param("userId") Long userId);
}
