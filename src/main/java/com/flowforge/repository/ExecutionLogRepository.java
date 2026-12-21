package com.flowforge.repository;

import com.flowforge.entity.ExecutionLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

public interface ExecutionLogRepository extends JpaRepository<ExecutionLog, Long> {

    Page<ExecutionLog> findByExecutionId(Long executionId, Pageable pageable);

    @Query("select l.stepName, count(l) from ExecutionLog l where l.status = com.flowforge.enums.LogStatus.FAILED " +
            "and l.execution.workflow.team.id in :teamIds group by l.stepName order by count(l) desc")
    List<Object[]> countFailuresByStep(@Param("teamIds") Collection<Long> teamIds, Pageable pageable);

    @Modifying
    @Transactional
    @Query("delete from ExecutionLog l where l.execution.id in (select e.id from WorkflowExecution e where e.workflow.id = :workflowId)")
    void deleteByWorkflowId(@Param("workflowId") Long workflowId);
}
