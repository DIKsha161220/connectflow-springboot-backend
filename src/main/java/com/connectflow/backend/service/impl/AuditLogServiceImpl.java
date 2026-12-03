package com.connectflow.backend.service.impl;

import com.connectflow.backend.dto.AuditLogResponse;
import com.connectflow.backend.entity.AuditLog;
import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.exception.ResourceNotFoundException;
import com.connectflow.backend.repository.AuditLogRepository;
import com.connectflow.backend.security.FieldEncryptionUtil;
import com.connectflow.backend.service.AuditLogService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.util.List;

@Service
public class AuditLogServiceImpl implements AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditLogServiceImpl(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditLogResponse> findAll() {
        return auditLogRepository.findAllByOrderByCreatedAtDesc()
                .stream().map(DtoMapper::audit).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AuditLogResponse findById(Long auditId) {
        return auditLogRepository.findById(auditId)
                .map(DtoMapper::audit)
                .orElseThrow(() -> new ResourceNotFoundException("Audit log not found"));
    }

    @Override
    @Transactional
    public void record(
            Employee actor,
            String entityType,
            Long entityId,
            String action,
            JsonNode oldValues,
            JsonNode newValues,
            InetAddress ipAddress) {
        AuditLog log = new AuditLog();
        log.setEmployee(actor);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setAction(action);
        log.setOldValues(FieldEncryptionUtil.maskPiiJson(oldValues, objectMapper));
        log.setNewValues(FieldEncryptionUtil.maskPiiJson(newValues, objectMapper));
        log.setIpAddress(ipAddress);
        auditLogRepository.save(log);
    }
}
