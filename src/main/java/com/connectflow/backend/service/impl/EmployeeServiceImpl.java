package com.connectflow.backend.service.impl;

import com.connectflow.backend.dto.EmployeeRequest;
import com.connectflow.backend.dto.EmployeeResponse;
import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.entity.Role;
import com.connectflow.backend.exception.BadRequestException;
import com.connectflow.backend.exception.ResourceNotFoundException;
import com.connectflow.backend.repository.EmployeeRepository;
import com.connectflow.backend.repository.RoleRepository;
import com.connectflow.backend.service.AuditLogService;
import com.connectflow.backend.service.EmployeeService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class EmployeeServiceImpl implements EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    public EmployeeServiceImpl(
            EmployeeRepository employeeRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            AuditLogService auditLogService,
            ObjectMapper objectMapper) {
        this.employeeRepository = employeeRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmployeeResponse> findAll() {
        return employeeRepository.findAll().stream()
                .filter(e -> Boolean.TRUE.equals(e.getActive()))
                .map(DtoMapper::employee)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EmployeeResponse findById(Long employeeId) {
        return DtoMapper.employee(requireEmployee(employeeId));
    }

    @Override
    @Transactional
    public EmployeeResponse create(EmployeeRequest request, Long actorId) {
        if (request.fullName() == null || request.fullName().isBlank()) {
            throw new BadRequestException("Full name is required");
        }
        if (request.email() == null || request.email().isBlank()) {
            throw new BadRequestException("Email is required");
        }
        if (request.roleId() == null) {
            throw new BadRequestException("Role ID is required");
        }
        if (request.password() == null || request.password().isBlank()) {
            throw new BadRequestException("A password is required when creating an employee");
        }
        if (employeeRepository.existsByEmailSafe(request.email())) {
            throw new BadRequestException("An employee with this email already exists");
        }

        Employee actor = requireEmployee(actorId);
        Employee employee = new Employee();
        employee.setFullName(request.fullName().trim());
        employee.setEmail(request.email().trim().toLowerCase());
        employee.setPhone(request.phone());
        employee.setPasswordHash(passwordEncoder.encode(request.password()));
        employee.setRole(requireActiveRole(request.roleId()));
        employee.setActive(request.active() == null || request.active());
        Employee saved = employeeRepository.save(employee);
        EmployeeResponse response = DtoMapper.employee(saved);
        auditLogService.record(actor, "employees", saved.getEmployeeId(), "CREATE",
                null, objectMapper.valueToTree(response), null);
        return response;
    }

    @Override
    @Transactional
    public EmployeeResponse update(Long employeeId, EmployeeRequest request, Long actorId) {
        Employee actor = requireEmployee(actorId);
        Employee employee = requireEmployee(employeeId);

        if (request.email() != null && !request.email().isBlank()) {
            if (!employee.getEmail().equalsIgnoreCase(request.email())
                    && employeeRepository.existsByEmailSafe(request.email())) {
                throw new BadRequestException("An employee with this email already exists");
            }
            employee.setEmail(request.email().trim().toLowerCase());
        }

        EmployeeResponse before = DtoMapper.employee(employee);
        if (request.fullName() != null && !request.fullName().isBlank()) {
            employee.setFullName(request.fullName().trim());
        }
        if (request.phone() != null) {
            employee.setPhone(request.phone());
        }
        if (request.roleId() != null) {
            if (actor.getEmployeeId().equals(employeeId)
                    && employee.getRole() != null
                    && !request.roleId().equals(employee.getRole().getRoleId())) {
                throw new BadRequestException("You cannot change your own role");
            }
            employee.setRole(requireActiveRole(request.roleId()));
        }
        if (request.active() != null) {
            if (Boolean.FALSE.equals(request.active())
                    && Boolean.TRUE.equals(employee.getActive())
                    && employee.getRole() != null
                    && "Administrative".equalsIgnoreCase(employee.getRole().getRoleName())) {
                long activeAdmins = employeeRepository.findAll().stream()
                        .filter(e -> Boolean.TRUE.equals(e.getActive())
                                && e.getRole() != null
                                && "Administrative".equalsIgnoreCase(e.getRole().getRoleName()))
                        .count();
                if (activeAdmins <= 1) {
                    throw new BadRequestException("Cannot deactivate the last active Admin");
                }
            }
            employee.setActive(request.active());
        }
        if (request.password() != null && !request.password().isBlank()) {
            employee.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        EmployeeResponse response = DtoMapper.employee(employeeRepository.save(employee));
        auditLogService.record(actor, "employees", employeeId, "UPDATE",
                objectMapper.valueToTree(before), objectMapper.valueToTree(response), null);
        return response;
    }

    @Override
    @Transactional
    public void delete(Long employeeId) {
        Employee employee = requireEmployee(employeeId);
        if (Boolean.TRUE.equals(employee.getActive())
                && employee.getRole() != null
                && "Administrative".equalsIgnoreCase(employee.getRole().getRoleName())) {
            long activeAdmins = employeeRepository.findAll().stream()
                    .filter(e -> Boolean.TRUE.equals(e.getActive())
                            && e.getRole() != null
                            && "Administrative".equalsIgnoreCase(e.getRole().getRoleName()))
                    .count();
            if (activeAdmins <= 1) {
                throw new BadRequestException("Cannot deactivate the last active Admin");
            }
        }
        EmployeeResponse before = DtoMapper.employee(employee);
        // Soft-delete for IT Act / SOC 2 offboarding compliance
        employee.setActive(false);
        employeeRepository.save(employee);
        try {
            auditLogService.record(employee, "employees", employeeId, "DELETE",
                    objectMapper.valueToTree(before), null, null);
        } catch (Exception ignored) {}
    }

    private Employee requireEmployee(Long employeeId) {
        if (employeeId == null) {
            throw new BadRequestException("Employee ID is required");
        }
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
    }

    private Role requireActiveRole(Long roleId) {
        if (roleId == null) {
            return roleRepository.findAll().stream().filter(r -> Boolean.TRUE.equals(r.getActive())).findFirst().orElse(null);
        }
        return roleRepository.findById(roleId)
                .filter(Role::getActive)
                .orElseThrow(() -> new BadRequestException("The selected role is inactive or not found"));
    }
}
