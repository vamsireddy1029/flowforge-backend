package com.flowforge.repository;

import com.flowforge.entity.Workflow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WorkflowRepository extends JpaRepository<Workflow, Long>, JpaSpecificationExecutor<Workflow> {

    @Override
    @EntityGraph(attributePaths = {"team", "createdBy"})
    Optional<Workflow> findById(Long id);

    @Override
    @EntityGraph(attributePaths = {"team", "createdBy"})
    Page<Workflow> findAll(org.springframework.data.jpa.domain.Specification<Workflow> spec, Pageable pageable);

    boolean existsByTeamId(Long teamId);

    long countByTeamIdIn(Collection<Long> teamIds);

    @Query("select count(w) from Workflow w where w.team.id in :teamIds and w.status = com.flowforge.enums.WorkflowStatus.ACTIVE")
    long countActive(@Param("teamIds") Collection<Long> teamIds);

    @Query("select w.id, w.name from Workflow w where w.team.id in :teamIds")
    List<Object[]> findIdAndNameByTeamIds(@Param("teamIds") Collection<Long> teamIds);

    @Modifying
    @Transactional
    @Query("update Workflow w set w.createdBy = null where w.createdBy.id = :userId")
    void clearCreatedBy(@Param("userId") Long userId);
}
