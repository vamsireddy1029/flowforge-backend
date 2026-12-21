package com.flowforge.repository;

import com.flowforge.entity.TeamMember;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

    Optional<TeamMember> findByTeamIdAndUserId(Long teamId, Long userId);

    boolean existsByTeamIdAndUserId(Long teamId, Long userId);

    @EntityGraph(attributePaths = "user")
    Page<TeamMember> findByTeamId(Long teamId, Pageable pageable);

    @Query("select m.team.id from TeamMember m where m.user.id = :userId")
    List<Long> findTeamIdsByUserId(@Param("userId") Long userId);

    @Query("select m from TeamMember m where m.user.id = :userId and m.team.id in :teamIds")
    List<TeamMember> findByUserIdAndTeamIds(@Param("userId") Long userId, @Param("teamIds") List<Long> teamIds);

    @Modifying
    @Transactional
    @Query("delete from TeamMember m where m.team.id = :teamId")
    void deleteByTeamId(@Param("teamId") Long teamId);

    @Modifying
    @Transactional
    @Query("delete from TeamMember m where m.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}
