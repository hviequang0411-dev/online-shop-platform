package spring.backend.m_bl5_g1_su25.OnlineShopping.Admin.audit.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

@Entity
@Table(name = "audit_log")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_id")
    Long auditId;

    @Column(name = "actor_id")
    Integer actorId;

    @Column(name = "actor_username", length = 100)
    String actorUsername;

    @Column(nullable = false, length = 80)
    String action;

    @Column(name = "entity_type", nullable = false, length = 80)
    String entityType;

    @Column(name = "entity_id", length = 80)
    String entityId;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "detail", columnDefinition = "JSON")
    String detail;

    @Column(length = 64)
    String ip;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    LocalDateTime createdAt;
}
