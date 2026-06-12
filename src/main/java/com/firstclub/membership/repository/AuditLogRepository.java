package com.firstclub.membership.repository;

import com.firstclub.membership.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Append-only. Spring Data exposes delete/update methods on the interface, but the
 * application never calls them — AuditLog rows are only ever inserted and read.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findByUserIdOrderByTimestampAsc(Long userId);
}
