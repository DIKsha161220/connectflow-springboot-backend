package com.connectflow.backend.service;

import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.entity.InstituteContact;
import com.connectflow.backend.exception.ResourceNotFoundException;
import com.connectflow.backend.repository.EmployeeRepository;
import com.connectflow.backend.repository.InstituteContactRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Implements DPDP Act 2023 (India) & IT Act 2000 operational controls:
 * - Consent recording & withdrawal
 * - Right to Access (Data Export)
 * - Right to Erasure (PII Anonymization)
 * - 5-Year Data Retention Auto-Purge
 */
@Service
public class DpdpComplianceService {

    private static final Logger log = LoggerFactory.getLogger(DpdpComplianceService.class);

    private final EmployeeRepository employeeRepository;
    private final InstituteContactRepository contactRepository;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    @Value("${app.dpdp.retention-years:5}")
    private int retentionYears;

    public DpdpComplianceService(
            EmployeeRepository employeeRepository,
            InstituteContactRepository contactRepository,
            AuditLogService auditLogService,
            ObjectMapper objectMapper) {
        this.employeeRepository = employeeRepository;
        this.contactRepository = contactRepository;
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getComplianceStatus() {
        List<Employee> employees = employeeRepository.findAll();
        List<InstituteContact> contacts = contactRepository.findAll();

        long consentedEmployees = employees.stream()
                .filter(e -> Boolean.TRUE.equals(e.getConsentGiven()))
                .count();
        long consentedContacts = contacts.stream()
                .filter(c -> Boolean.TRUE.equals(c.getConsentGiven()))
                .count();

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("frameworks", List.of("DPDP Act 2023 (India)", "IT Act 2000 (Section 43A & 72A)"));
        status.put("fieldLevelEncryption", "AES-256-GCM (JPA @Convert)");
        status.put("passwordHashing", "BCrypt");
        status.put("blindIndexHashing", "SHA-256");
        status.put("auditLogPiiMasking", true);
        status.put("retentionPeriodYears", retentionYears);
        status.put("protectedPersonalDataFields", List.of(
                "employees.full_name",
                "employees.email",
                "employees.phone",
                "employees.date_of_birth",
                "institute_contacts.contact_name",
                "institute_contacts.email",
                "institute_contacts.phone",
                "institute_contacts.date_of_birth",
                "call_logs.contact_person",
                "call_logs.contact_phone",
                "visits.contact_person",
                "visits.contact_phone",
                "institutes.reference_by"
        ));
        status.put("totalEmployees", employees.size());
        status.put("consentedEmployees", consentedEmployees);
        status.put("totalContacts", contacts.size());
        status.put("consentedContacts", consentedContacts);
        return status;
    }

    @Transactional
    public Map<String, Object> updateContactConsent(Long contactId, boolean consentGiven, String purpose) {
        InstituteContact contact = contactRepository.findById(contactId)
                .orElseThrow(() -> new ResourceNotFoundException("Institute contact not found"));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        contact.setConsentGiven(consentGiven);
        contact.setConsentAt(now);
        if (purpose != null && !purpose.isBlank()) {
            contact.setConsentPurpose(purpose.trim());
        }
        if (consentGiven && contact.getRetentionExpiresAt() == null) {
            contact.setRetentionExpiresAt(now.plusYears(retentionYears));
        }
        contactRepository.save(contact);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("contactId", contact.getContactId());
        result.put("consentGiven", contact.getConsentGiven());
        result.put("consentAt", contact.getConsentAt());
        result.put("consentPurpose", contact.getConsentPurpose());
        result.put("retentionExpiresAt", contact.getRetentionExpiresAt());

        try {
            auditLogService.record(null, "institute_contacts", contactId, "UPDATE",
                    null, objectMapper.valueToTree(result), null);
        } catch (Exception e) {
            log.warn("Failed to record erasure audit log for contactId={}", contactId, e);
        }

        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> exportContactData(Long contactId) {
        InstituteContact contact = contactRepository.findById(contactId)
                .orElseThrow(() -> new ResourceNotFoundException("Institute contact not found"));
        Map<String, Object> export = new LinkedHashMap<>();
        export.put("contactId", contact.getContactId());
        export.put("instituteId", contact.getInstitute() != null ? contact.getInstitute().getInstituteId() : null);
        export.put("contactName", contact.getContactName());
        export.put("designation", contact.getDesignation());
        export.put("email", contact.getEmail());
        export.put("phone", contact.getPhone());
        export.put("dateOfBirth", contact.getDateOfBirth());
        export.put("consentGiven", contact.getConsentGiven());
        export.put("consentAt", contact.getConsentAt());
        export.put("consentPurpose", contact.getConsentPurpose());
        export.put("retentionExpiresAt", contact.getRetentionExpiresAt());
        export.put("anonymizedAt", contact.getAnonymizedAt());
        export.put("createdAt", contact.getCreatedAt());
        export.put("exportedAt", OffsetDateTime.now(ZoneOffset.UTC));
        return export;
    }

    @Transactional
    public Map<String, Object> eraseContactData(Long contactId) {
        InstituteContact contact = contactRepository.findById(contactId)
                .orElseThrow(() -> new ResourceNotFoundException("Institute contact not found"));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        contact.setContactName("REDACTED");
        contact.setEmail(null);
        contact.setEmailHash(null);
        contact.setPhone(null);
        contact.setPhoneHash(null);
        contact.setDateOfBirth(null);
        contact.setNotes(null);
        contact.setConsentGiven(false);
        contact.setActive(false);
        contact.setAnonymizedAt(now);
        contactRepository.save(contact);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("contactId", contactId);
        result.put("erased", true);
        result.put("anonymizedAt", now);

        try {
            auditLogService.record(null, "institute_contacts", contactId, "DELETE",
                    null, objectMapper.valueToTree(result), null);
        } catch (Exception e) {
            log.warn("Failed to record erasure audit log for contactId={}", contactId, e);
        }

        return result;
    }

    /**
     * Daily 02:00 UTC scheduled retention enforcement job (DPDP Act 5-year limit).
     */
    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public Map<String, Object> runRetentionPurge() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        int anonymizedContacts = 0;
        int anonymizedEmployees = 0;

        List<InstituteContact> expiredContacts = contactRepository
                .findAllByRetentionExpiresAtBeforeAndAnonymizedAtIsNull(now);
        for (InstituteContact contact : expiredContacts) {
            contact.setContactName("REDACTED");
            contact.setEmail(null);
            contact.setEmailHash(null);
            contact.setPhone(null);
            contact.setPhoneHash(null);
            contact.setDateOfBirth(null);
            contact.setNotes(null);
            contact.setConsentGiven(false);
            contact.setActive(false);
            contact.setAnonymizedAt(now);
            contactRepository.save(contact);
            anonymizedContacts++;
        }

        List<Employee> expiredEmployees = employeeRepository
                .findAllByRetentionExpiresAtBeforeAndAnonymizedAtIsNull(now);
        for (Employee emp : expiredEmployees) {
            if (!Boolean.TRUE.equals(emp.getActive())) {
                emp.setFullName("REDACTED");
                emp.setEmail("redacted-" + emp.getEmployeeId() + "@invalid");
                emp.setEmailHash(null);
                emp.setPhone(null);
                emp.setDateOfBirth(null);
                emp.setConsentGiven(false);
                emp.setAnonymizedAt(now);
                employeeRepository.save(emp);
                anonymizedEmployees++;
            }
        }

        if (anonymizedContacts > 0 || anonymizedEmployees > 0) {
            log.info("DPDP 5-year retention purge completed: contacts={}, employees={}",
                    anonymizedContacts, anonymizedEmployees);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("checkedAt", now);
        summary.put("retentionYears", retentionYears);
        summary.put("anonymizedContacts", anonymizedContacts);
        summary.put("anonymizedEmployees", anonymizedEmployees);
        return summary;
    }
}
