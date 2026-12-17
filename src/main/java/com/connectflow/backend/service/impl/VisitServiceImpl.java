package com.connectflow.backend.service.impl;

import com.connectflow.backend.dto.VisitRequest;
import com.connectflow.backend.dto.VisitResponse;
import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.entity.Institute;
import com.connectflow.backend.entity.InstituteContact;
import com.connectflow.backend.entity.Visit;
import com.connectflow.backend.enums.VisitStatus;
import com.connectflow.backend.exception.BadRequestException;
import com.connectflow.backend.exception.ResourceNotFoundException;
import com.connectflow.backend.repository.EmployeeRepository;
import com.connectflow.backend.repository.FollowUpRepository;
import com.connectflow.backend.repository.InstituteContactRepository;
import com.connectflow.backend.repository.InstituteRepository;
import com.connectflow.backend.repository.VisitRepository;
import com.connectflow.backend.security.EmployeePrincipal;
import com.connectflow.backend.service.AuditLogService;
import com.connectflow.backend.service.InstituteService;
import com.connectflow.backend.service.VisitService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetAddress;
import java.util.List;

@Service
public class VisitServiceImpl implements VisitService {

    private final VisitRepository visitRepository;
    private final EmployeeRepository employeeRepository;
    private final InstituteContactRepository contactRepository;
    private final FollowUpRepository followUpRepository;
    private final InstituteRepository instituteRepository;
    private final InstituteService instituteService;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    public VisitServiceImpl(
            VisitRepository visitRepository,
            EmployeeRepository employeeRepository,
            InstituteContactRepository contactRepository,
            FollowUpRepository followUpRepository,
            InstituteRepository instituteRepository,
            InstituteService instituteService,
            AuditLogService auditLogService,
            ObjectMapper objectMapper) {
        this.visitRepository = visitRepository;
        this.employeeRepository = employeeRepository;
        this.contactRepository = contactRepository;
        this.followUpRepository = followUpRepository;
        this.instituteRepository = instituteRepository;
        this.instituteService = instituteService;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public VisitResponse create(VisitRequest request, EmployeePrincipal principal, InetAddress ipAddress) {
        requireVisitAccess(principal);
        Institute institute = instituteService.requireVisibleEntity(request.instituteId(), principal);
        Long actorId = principal != null ? principal.getEmployeeId() : null;
        Employee actor = requireEmployee(actorId);

        java.time.OffsetDateTime cutoff = java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusSeconds(60);
        boolean duplicate = visitRepository.findAllByEmployee_EmployeeIdOrderByVisitDatetimeDesc(actor.getEmployeeId())
                .stream()
                .anyMatch(existing -> existing.getCreatedAt() != null
                        && existing.getCreatedAt().isAfter(cutoff)
                        && existing.getInstitute() != null
                        && existing.getInstitute().getInstituteId().equals(institute.getInstituteId())
                        && java.util.Objects.equals(existing.getVisitDatetime(), request.visitDatetime()));
        if (duplicate) {
            throw new org.springframework.dao.DataIntegrityViolationException("This visit was already saved");
        }
        Visit visit = new Visit();
        visit.setInstitute(institute);
        visit.setEmployee(actor);
        visit.setVisitDatetime(request.visitDatetime());
        visit.setVisitStatus(request.status() != null ? request.status().getValue() : VisitStatus.SCHEDULED.getValue());
        visit.setContactPerson(request.contactPerson());
        visit.setContactPhone(request.contactPhone());
        visit.setPurpose(request.purpose());
        visit.setNotes(request.notes());
        if (request.contactId() != null) {
            InstituteContact contact = contactRepository.findById(request.contactId())
                    .orElseThrow(() -> new ResourceNotFoundException("Institute contact not found"));
            if (!contact.getInstitute().getInstituteId().equals(institute.getInstituteId())) {
                throw new BadRequestException("The selected contact does not belong to this institute");
            }
            visit.setContact(contact);
        }

        Visit saved = visitRepository.save(visit);
        if (request.status() != VisitStatus.CANCELLED) {
            try {
                FollowUpAutoHelper.syncAfterActivity(
                        followUpRepository,
                        instituteRepository,
                        institute,
                        actor != null ? actor : requireEmployee(null),
                        null,
                        request.visitDatetime(),
                        null,
                        null,
                        false);
            } catch (Exception ignored) {}
        }
        VisitResponse response = DtoMapper.visit(saved);
        auditLogService.record(actor, "visits", saved.getVisitId(), "CREATE",
                null, objectMapper.valueToTree(response), ipAddress);
        return response;
    }

    @Override
    @Transactional
    public VisitResponse update(
            Long visitId,
            VisitRequest request,
            EmployeePrincipal principal,
            InetAddress ipAddress) {
        requireVisitAccess(principal);
        Visit visit = visitRepository.findById(visitId)
                .orElseThrow(() -> new ResourceNotFoundException("Visit not found"));
        instituteService.requireVisibleEntity(visit.getInstitute().getInstituteId(), principal);
        Institute targetInstitute = instituteService.requireVisibleEntity(request.instituteId(), principal);
        Long actorId = principal != null ? principal.getEmployeeId() : null;
        Employee actor = requireEmployee(actorId);

        VisitResponse before = DtoMapper.visit(visit);

        visit.setInstitute(targetInstitute);
        visit.setVisitDatetime(request.visitDatetime());
        if (request.status() != null) {
            visit.setVisitStatus(request.status().getValue());
        }
        visit.setContactPerson(request.contactPerson());
        visit.setContactPhone(request.contactPhone());
        visit.setPurpose(request.purpose());
        visit.setNotes(request.notes());

        if (request.contactId() != null) {
            InstituteContact contact = contactRepository.findById(request.contactId())
                    .orElseThrow(() -> new ResourceNotFoundException("Institute contact not found"));
            if (!contact.getInstitute().getInstituteId().equals(targetInstitute.getInstituteId())) {
                throw new BadRequestException("The selected contact does not belong to this institute");
            }
            visit.setContact(contact);
        } else {
            visit.setContact(null);
        }

        Visit saved = visitRepository.save(visit);
        if (request.status() == VisitStatus.COMPLETED) {
            try {
                FollowUpAutoHelper.syncAfterActivity(
                        followUpRepository,
                        instituteRepository,
                        targetInstitute,
                        actor != null ? actor : requireEmployee(null),
                        null,
                        saved.getVisitDatetime(),
                        null,
                        null,
                        false);
            } catch (Exception ignored) {}
        }
        VisitResponse response = DtoMapper.visit(saved);
        if (actor != null) {
            auditLogService.record(actor, "visits", saved.getVisitId(), "UPDATE",
                    objectMapper.valueToTree(before), objectMapper.valueToTree(response), ipAddress);
        }
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public VisitResponse findById(Long visitId, EmployeePrincipal actor) {
        requireVisitAccess(actor);
        Visit visit = visitRepository.findById(visitId)
                .orElseThrow(() -> new ResourceNotFoundException("Visit not found"));
        instituteService.requireVisibleEntity(visit.getInstitute().getInstituteId(), actor);
        return DtoMapper.visit(visit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VisitResponse> findAll(EmployeePrincipal actor) {
        requireVisitAccess(actor);
        List<Visit> visits;
        if (actor == null || actor.getRoleName() == null || actor.getRoleName().equalsIgnoreCase("Administrative")) {
            visits = visitRepository.findAllByOrderByVisitDatetimeDesc();
        } else {
            visits = visitRepository.findAllByEmployee_EmployeeIdOrderByVisitDatetimeDesc(actor.getEmployeeId());
        }
        return visits.stream().map(DtoMapper::visit).toList();
    }

    @Override
    @Transactional
    public VisitResponse updateStatus(
            Long visitId,
            VisitStatus status,
            EmployeePrincipal principal,
            InetAddress ipAddress) {
        requireVisitAccess(principal);
        Visit visit = visitRepository.findById(visitId)
                .orElseThrow(() -> new ResourceNotFoundException("Visit not found"));
        instituteService.requireVisibleEntity(visit.getInstitute().getInstituteId(), principal);
        Long actorId = principal != null ? principal.getEmployeeId() : null;
        Employee actor = requireEmployee(actorId);
        VisitResponse before = DtoMapper.visit(visit);
        if (status != null) {
            visit.setVisitStatus(status.getValue());
        }
        VisitResponse response = DtoMapper.visit(visitRepository.save(visit));
        if (status == VisitStatus.COMPLETED) {
            try {
                FollowUpAutoHelper.syncAfterActivity(
                        followUpRepository,
                        instituteRepository,
                        visit.getInstitute(),
                        actor != null ? actor : requireEmployee(null),
                        null,
                        visit.getVisitDatetime(),
                        null,
                        null,
                        false);
            } catch (Exception ignored) {}
        }
        if (actor != null) {
            auditLogService.record(actor, "visits", visit.getVisitId(), "UPDATE",
                    objectMapper.valueToTree(before), objectMapper.valueToTree(response), ipAddress);
        }
        return response;
    }

    @Override
    @Transactional
    public void delete(Long visitId, EmployeePrincipal actor) {
        Visit visit = visitRepository.findById(visitId)
                .orElseThrow(() -> new ResourceNotFoundException("Visit not found"));
        VisitResponse oldState = DtoMapper.visit(visit);
        visitRepository.delete(visit);
        if (actor != null) {
            Employee deleter = requireEmployee(actor.getEmployeeId());
            auditLogService.record(deleter, "visits", visitId, "DELETE",
                    objectMapper.valueToTree(oldState), null, null);
        }
    }

    private void requireVisitAccess(EmployeePrincipal principal) {
        if (principal == null || principal.getRoleName() == null) return;
        if (!principal.getRoleName().equalsIgnoreCase("Administrative")
                && !principal.getRoleName().equalsIgnoreCase("On-field Employee")) {
            throw new AccessDeniedException("This role cannot manage visits");
        }
    }

    private Employee requireEmployee(Long employeeId) {
        if (employeeId == null) {
            throw new AccessDeniedException("Authenticated employee is required");
        }
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
    }
}
