package com.connectflow.backend.service.impl;

import com.connectflow.backend.dto.FollowUpRequest;
import com.connectflow.backend.dto.FollowUpResponse;
import com.connectflow.backend.entity.CallLog;
import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.entity.FollowUp;
import com.connectflow.backend.entity.Institute;
import com.connectflow.backend.enums.FollowUpStatus;
import com.connectflow.backend.exception.BadRequestException;
import com.connectflow.backend.exception.ResourceNotFoundException;
import com.connectflow.backend.repository.CallLogRepository;
import com.connectflow.backend.repository.EmployeeRepository;
import com.connectflow.backend.repository.FollowUpRepository;
import com.connectflow.backend.repository.InstituteRepository;
import com.connectflow.backend.service.AuditLogService;
import com.connectflow.backend.service.FollowUpService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class FollowUpServiceImpl implements FollowUpService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    private final FollowUpRepository followUpRepository;
    private final InstituteRepository instituteRepository;
    private final EmployeeRepository employeeRepository;
    private final CallLogRepository callLogRepository;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public FollowUpServiceImpl(
            FollowUpRepository followUpRepository,
            InstituteRepository instituteRepository,
            EmployeeRepository employeeRepository,
            CallLogRepository callLogRepository,
            AuditLogService auditLogService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.followUpRepository = followUpRepository;
        this.instituteRepository = instituteRepository;
        this.employeeRepository = employeeRepository;
        this.callLogRepository = callLogRepository;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FollowUpResponse> findAll() {
        return followUpRepository.findAll().stream().map(DtoMapper::followUp).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public FollowUpResponse findById(Long followUpId) {
        return followUpRepository.findById(followUpId)
                .map(DtoMapper::followUp)
                .orElseThrow(() -> new ResourceNotFoundException("Follow-up not found"));
    }

    @Override
    @Transactional
    public FollowUpResponse create(FollowUpRequest request, Long actorId, InetAddress ipAddress) {
        Employee actor = requireEmployee(actorId);
        Institute institute = instituteRepository.findById(request.instituteId())
                .orElseThrow(() -> new ResourceNotFoundException("Institute not found"));

        if (request.scheduledAt() != null) {
            LocalDate newDate = request.scheduledAt().atZoneSameInstant(BUSINESS_ZONE).toLocalDate();
            List<FollowUp> existingPending = followUpRepository
                    .findAllByInstitute_InstituteIdAndFollowUpStatus(institute.getInstituteId(), FollowUpStatus.PENDING.getValue());
            OffsetDateTime completedNow = OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
            for (FollowUp prev : existingPending) {
                LocalDate prevDate = prev.getScheduledAt() != null
                        ? prev.getScheduledAt().atZoneSameInstant(BUSINESS_ZONE).toLocalDate()
                        : null;
                if (prevDate != null && !prevDate.equals(newDate)) {
                    FollowUpResponse beforePrev = DtoMapper.followUp(prev);
                    prev.setFollowUpStatus(FollowUpStatus.COMPLETED.getValue());
                    prev.setCompletedAt(completedNow);
                    prev.setCompletedBy(actor);
                    prev.setUpdatedBy(actor);
                    FollowUp savedPrev = followUpRepository.save(prev);
                    auditLogService.record(actor, "follow_ups", savedPrev.getFollowUpId(), "UPDATE",
                            objectMapper.valueToTree(beforePrev), objectMapper.valueToTree(DtoMapper.followUp(savedPrev)), ipAddress);
                }
            }
            institute.setNextFollowUpAt(request.scheduledAt());
            instituteRepository.save(institute);
        }

        FollowUp followUp = new FollowUp();
        followUp.setInstitute(institute);
        followUp.setEmployee(actor);
        followUp.setCreatedBy(actor);
        followUp.setUpdatedBy(actor);
        followUp.setScheduledAt(request.scheduledAt());
        followUp.setFollowUpStatus(FollowUpStatus.PENDING.getValue());
        followUp.setNotes(request.notes());
        if (request.relatedCallId() != null) {
            CallLog call = callLogRepository.findById(request.relatedCallId())
                    .orElseThrow(() -> new ResourceNotFoundException("Call log not found"));
            if (!call.getInstitute().getInstituteId().equals(institute.getInstituteId())) {
                throw new BadRequestException("The selected call does not belong to this institute");
            }
            followUp.setRelatedCall(call);
        }

        FollowUp saved = followUpRepository.save(followUp);
        FollowUpResponse response = DtoMapper.followUp(saved);
        auditLogService.record(actor, "follow_ups", saved.getFollowUpId(), "CREATE",
                null, objectMapper.valueToTree(response), ipAddress);
        return response;
    }

    @Override
    @Transactional
    public FollowUpResponse update(Long followUpId, FollowUpRequest request, Long actorId, InetAddress ipAddress) {
        Employee actor = requireEmployee(actorId);
        FollowUp existing = followUpRepository.findById(followUpId)
                .orElseThrow(() -> new ResourceNotFoundException("Follow-up not found"));
        Institute targetInstitute = request.instituteId() != null
                ? instituteRepository.findById(request.instituteId())
                        .orElseThrow(() -> new ResourceNotFoundException("Institute not found"))
                : existing.getInstitute();

        LocalDate oldDate = existing.getScheduledAt() != null
                ? existing.getScheduledAt().atZoneSameInstant(BUSINESS_ZONE).toLocalDate()
                : null;
        LocalDate newDate = request.scheduledAt() != null
                ? request.scheduledAt().atZoneSameInstant(BUSINESS_ZONE).toLocalDate()
                : oldDate;

        boolean wasPending = FollowUpStatus.PENDING.getValue().equalsIgnoreCase(existing.getFollowUpStatus())
                && oldDate != null;
        boolean dateChanged = oldDate != null && newDate != null && !newDate.equals(oldDate);

        if (wasPending && dateChanged && request.scheduledAt() != null) {
            // Auto-complete the previous pending follow-up without needing to click Done, then schedule the new date
            FollowUpResponse before = DtoMapper.followUp(existing);
            existing.setFollowUpStatus(FollowUpStatus.COMPLETED.getValue());
            existing.setCompletedAt(OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
            existing.setCompletedBy(actor);
            existing.setUpdatedBy(actor);
            FollowUp completedOld = followUpRepository.save(existing);
            auditLogService.record(actor, "follow_ups", followUpId, "UPDATE",
                    objectMapper.valueToTree(before), objectMapper.valueToTree(DtoMapper.followUp(completedOld)), ipAddress);

            FollowUp nextFollowUp = new FollowUp();
            nextFollowUp.setInstitute(targetInstitute);
            nextFollowUp.setEmployee(actor);
            nextFollowUp.setCreatedBy(actor);
            nextFollowUp.setUpdatedBy(actor);
            nextFollowUp.setScheduledAt(request.scheduledAt());
            nextFollowUp.setFollowUpStatus(FollowUpStatus.PENDING.getValue());
            nextFollowUp.setNotes(request.notes() != null ? request.notes() : existing.getNotes());
            FollowUp savedNext = followUpRepository.save(nextFollowUp);

            targetInstitute.setNextFollowUpAt(request.scheduledAt());
            instituteRepository.save(targetInstitute);

            FollowUpResponse nextResp = DtoMapper.followUp(savedNext);
            auditLogService.record(actor, "follow_ups", savedNext.getFollowUpId(), "CREATE",
                    null, objectMapper.valueToTree(nextResp), ipAddress);
            return nextResp;
        }

        FollowUpResponse before = DtoMapper.followUp(existing);
        existing.setInstitute(targetInstitute);
        if (request.scheduledAt() != null) {
            existing.setScheduledAt(request.scheduledAt());
        }
        if (request.notes() != null) {
            existing.setNotes(request.notes());
        }
        existing.setUpdatedBy(actor);
        if (FollowUpStatus.COMPLETED.getValue().equalsIgnoreCase(existing.getFollowUpStatus())) {
            existing.setFollowUpStatus(FollowUpStatus.PENDING.getValue());
            existing.setCompletedAt(null);
            existing.setCompletedBy(null);
        }

        FollowUp saved = followUpRepository.save(existing);
        if (request.scheduledAt() != null) {
            targetInstitute.setNextFollowUpAt(request.scheduledAt());
            instituteRepository.save(targetInstitute);
        }
        FollowUpResponse response = DtoMapper.followUp(saved);
        auditLogService.record(actor, "follow_ups", followUpId, "UPDATE",
                objectMapper.valueToTree(before), objectMapper.valueToTree(response), ipAddress);
        return response;
    }

    @Override
    @Transactional
    public FollowUpResponse complete(Long followUpId, Long actorId, InetAddress ipAddress) {
        Employee actor = requireEmployee(actorId);
        FollowUp followUp = followUpRepository.findById(followUpId)
                .orElseThrow(() -> new ResourceNotFoundException("Follow-up not found"));
        if (FollowUpStatus.COMPLETED.getValue().equals(followUp.getFollowUpStatus())) {
            throw new BadRequestException("Follow-up is already completed");
        }
        FollowUpResponse before = DtoMapper.followUp(followUp);
        followUp.setFollowUpStatus(FollowUpStatus.COMPLETED.getValue());
        followUp.setCompletedAt(OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        followUp.setCompletedBy(actor);
        followUp.setUpdatedBy(actor);

        FollowUpResponse response = DtoMapper.followUp(followUpRepository.save(followUp));
        auditLogService.record(actor, "follow_ups", followUpId, "UPDATE",
                objectMapper.valueToTree(before), objectMapper.valueToTree(response), ipAddress);
        return response;
    }

    private Employee requireEmployee(Long employeeId) {
        if (employeeId != null) {
            return employeeRepository.findById(employeeId)
                    .orElseGet(() -> employeeRepository.findAll().stream().findFirst().orElse(null));
        }
        return employeeRepository.findAll().stream().findFirst().orElse(null);
    }
}
