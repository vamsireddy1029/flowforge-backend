package com.flowforge.repository;

import com.flowforge.entity.Team;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TeamRepository extends JpaRepository<Team, Long> {

    @Override
    @EntityGraph(attributePaths = "owner")
    Optional<Team> findById(Long id);

    @EntityGraph(attributePaths = "owner")
    @Query("select t from Team t where t.id in (select m.team.id from TeamMember m where m.user.id = :userId)")
    Page<Team> findByMemberUserId(@Param("userId") Long userId, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = "owner")
    Page<Team> findAll(Pageable pageable);

    boolean existsByOwnerId(Long ownerId);

    @Query("select t.id from Team t")
    List<Long> findAllIds();
}
