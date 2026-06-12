package com.firstclub.membership.service.audit;

import com.firstclub.membership.model.AuditLog;
import com.firstclub.membership.enums.AuditEventType;
import com.firstclub.membership.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Writes to the append-only audit trail. Only ever inserts — never updates or deletes.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepo;

    public void record(Long userId, AuditEventType eventType, String fromValue, String toValue) {
        auditLogRepo.save(AuditLog.builder()
                .userId(userId)
                .eventType(eventType)
                .fromValue(fromValue)
                .toValue(toValue)
                .timestamp(Instant.now())
                .build());
    }
}
