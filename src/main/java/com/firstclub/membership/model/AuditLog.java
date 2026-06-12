package com.firstclub.membership.model;

import com.firstclub.membership.enums.AuditEventType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Immutable, append-only audit trail. Rows are inserted, never updated or deleted.
 * No setter-driven mutation is exposed beyond construction.
 */
@Entity
@Table(name = "audit_log")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false)
    private AuditEventType eventType;

    @Column(name = "from_value")
    private String fromValue;

    @Column(name = "to_value")
    private String toValue;

    @Column(nullable = false)
    private Instant timestamp;
}
