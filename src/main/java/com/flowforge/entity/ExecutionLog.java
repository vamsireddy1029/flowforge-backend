package com.flowforge.entity;

import com.flowforge.enums.LogStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Nationalized;

import java.time.LocalDateTime;

@Entity
@Table(name = "execution_logs", indexes = @Index(name = "idx_logs_execution", columnList = "execution_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ExecutionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "execution_id", nullable = false, foreignKey = @ForeignKey(name = "fk_logs_execution"))
    private WorkflowExecution execution;

    /** Plain id (no FK) so history survives step deletion. */
    private Long stepId;

    @Column(nullable = false, length = 150)
    private String stepName;

    private int stepOrder;

    /** Which attempt (retryCount) of the execution produced this log line. */
    private int attempt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LogStatus status;

    @Nationalized
    @Column(length = 100000)
    private String inputData;

    @Nationalized
    @Column(length = 100000)
    private String outputData;

    @Nationalized
    @Column(length = 2000)
    private String errorMessage;

    private LocalDateTime startedAt;

    private LocalDateTime completedAt;
}
