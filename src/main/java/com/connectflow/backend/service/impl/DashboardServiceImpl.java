package com.connectflow.backend.service.impl;

import com.connectflow.backend.dto.DashboardResponse;
import com.connectflow.backend.entity.CallLog;
import com.connectflow.backend.entity.FollowUp;
import com.connectflow.backend.entity.Institute;
import com.connectflow.backend.entity.Visit;
import com.connectflow.backend.enums.FollowUpStatus;
import com.connectflow.backend.repository.CallLogRepository;
import com.connectflow.backend.repository.EmployeeRepository;
import com.connectflow.backend.repository.FollowUpRepository;
import com.connectflow.backend.repository.InstituteContactRepository;
import com.connectflow.backend.repository.InstituteRepository;
import com.connectflow.backend.repository.VisitRepository;
import com.connectflow.backend.security.EmployeePrincipal;
import com.connectflow.backend.service.DashboardService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class DashboardServiceImpl implements DashboardService {

    private final EmployeeRepository employeeRepository;
    private final InstituteRepository instituteRepository;
    private final InstituteContactRepository contactRepository;
    private final CallLogRepository callLogRepository;
    private final VisitRepository visitRepository;
    private final FollowUpRepository followUpRepository;

    public DashboardServiceImpl(
            EmployeeRepository employeeRepository,
            InstituteRepository instituteRepository,
            InstituteContactRepository contactRepository,
            CallLogRepository callLogRepository,
            VisitRepository visitRepository,
            FollowUpRepository followUpRepository) {
        this.employeeRepository = employeeRepository;
        this.instituteRepository = instituteRepository;
        this.contactRepository = contactRepository;
        this.callLogRepository = callLogRepository;
        this.visitRepository = visitRepository;
        this.followUpRepository = followUpRepository;
    }

    @Override
    public DashboardResponse getDashboard() {
        return getDashboard(null);
    }

    @Override
    public DashboardResponse getDashboard(EmployeePrincipal actor) {
        if (actor == null || isAdministrative(actor)) {
            return new DashboardResponse(
                    employeeRepository.count(),
                    instituteRepository.count(),
                    contactRepository.count(),
                    callLogRepository.count(),
                    visitRepository.count(),
                    followUpRepository.count(),
                    followUpRepository.countByFollowUpStatus(FollowUpStatus.PENDING.getValue()),
                    followUpRepository.countByFollowUpStatus(FollowUpStatus.COMPLETED.getValue()));
        }

        Long actorId = actor.getEmployeeId();
        List<Institute> visibleInstitutes = instituteRepository.findAllByAssignedEmployee_EmployeeIdOrderByInstituteName(actorId);
        Set<Long> visibleInstituteIds = visibleInstitutes.stream()
                .map(Institute::getInstituteId)
                .collect(Collectors.toSet());

        long visibleContacts = visibleInstituteIds.stream()
                .mapToLong(id -> contactRepository.findAllByInstitute_InstituteIdOrderByContactName(id).size())
                .sum();

        List<CallLog> visibleCalls = callLogRepository.findAllByOrderByCallDatetimeDesc().stream()
                .filter(c -> (c.getEmployee() != null && actorId.equals(c.getEmployee().getEmployeeId()))
                        || (c.getInstitute() != null && visibleInstituteIds.contains(c.getInstitute().getInstituteId())))
                .toList();

        List<Visit> visibleVisits = visitRepository.findAllByOrderByVisitDatetimeDesc().stream()
                .filter(v -> (v.getEmployee() != null && actorId.equals(v.getEmployee().getEmployeeId()))
                        || (v.getInstitute() != null && visibleInstituteIds.contains(v.getInstitute().getInstituteId())))
                .toList();

        List<FollowUp> visibleFollowUps = followUpRepository.findAll().stream()
                .filter(f -> (f.getEmployee() != null && actorId.equals(f.getEmployee().getEmployeeId()))
                        || (f.getInstitute() != null && visibleInstituteIds.contains(f.getInstitute().getInstituteId())))
                .toList();

        long pendingFollowUps = visibleFollowUps.stream()
                .filter(f -> FollowUpStatus.PENDING.getValue().equalsIgnoreCase(f.getFollowUpStatus()))
                .count();
        long completedFollowUps = visibleFollowUps.stream()
                .filter(f -> FollowUpStatus.COMPLETED.getValue().equalsIgnoreCase(f.getFollowUpStatus()))
                .count();

        return new DashboardResponse(
                1L,
                visibleInstitutes.size(),
                visibleContacts,
                visibleCalls.size(),
                visibleVisits.size(),
                visibleFollowUps.size(),
                pendingFollowUps,
                completedFollowUps);
    }

    private static boolean isAdministrative(EmployeePrincipal actor) {
        if (actor == null || actor.getRoleName() == null) {
            return true;
        }
        String normalized = actor.getRoleName().trim();
        return "Administrative".equalsIgnoreCase(normalized) || "Admin".equalsIgnoreCase(normalized);
    }
}
