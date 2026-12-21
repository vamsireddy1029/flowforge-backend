package com.flowforge.entity;

import com.flowforge.enums.ExecutionStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Nationalized;

import java.time.LocalDateTime;

@Entity
@Table(name = "workflow_executions", indexes = {
        @Index(name = "idx_exec_workflow", columnList = "workflow_id"),
        @Index(name = "idx_exec_status", columnList = "status"),
        @Index(name = "idx_exec_created", columnList = "createdAt")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkflowExecution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_id", nullable = false, foreignKey = @ForeignKey(name = "fk_exec_workflow"))
    private Workflow workflow;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "triggered_by", foreignKey = @ForeignKey(name = "fk_exec_triggered_by"))
    private User triggeredBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExecutionStatus status;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;

    @Nationalized
    @Column(length = 2000)
    private String errorMessage;

    @Column(nullable = false)
    private int retryCount;

    /** JSON payload given by the caller; available to steps as {{trigger.*}}. */
    @Nationalized
    @Column(length = 100000)
    private String inputPayload;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
