package com.flowforge.repository;

import com.flowforge.entity.WorkflowStep;
import com.flowforge.enums.StepType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface WorkflowStepRepository extends JpaRepository<WorkflowStep, Long> {

    List<WorkflowStep> findByWorkflowIdOrderByStepOrderAscIdAsc(Long workflowId);

    Optional<WorkflowStep> findByIdAndWorkflowId(Long id, Long workflowId);

    long countByWorkflowId(Long workflowId);

    boolean existsByWorkflowIdAndStepType(Long workflowId, StepType stepType);

    @Modifying
    @Transactional
    @Query("delete from WorkflowStep s where s.workflow.id = :workflowId")
    void deleteByWorkflowId(@Param("workflowId") Long workflowId);
}
