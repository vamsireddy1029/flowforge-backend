package com.flowforge.entity;

import com.flowforge.enums.StepType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Nationalized;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "workflow_steps", indexes = @Index(name = "idx_steps_workflow_order", columnList = "workflow_id,stepOrder"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WorkflowStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_id", nullable = false, foreignKey = @ForeignKey(name = "fk_steps_workflow"))
    private Workflow workflow;

    @Column(nullable = false, length = 150)
    private String stepName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StepType stepType;

    @Column(nullable = false)
    private int stepOrder;

    /** Step configuration serialised as JSON text (NVARCHAR(MAX) on SQL Server). */
    @Nationalized
    @Column(length = 100000)
    private String configuration;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
