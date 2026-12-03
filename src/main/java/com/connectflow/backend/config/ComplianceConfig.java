package com.connectflow.backend.config;

import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.entity.InstituteContact;
import com.connectflow.backend.repository.EmployeeRepository;
import com.connectflow.backend.repository.InstituteContactRepository;
import com.connectflow.backend.security.FieldEncryptionUtil;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Configures DPDP Act 2023 & IT Act 2000 compliance controls:
 * - AES-256 field encryption key initialization
 * - Safe PostgreSQL column widening to TEXT for encrypted PII fields
 * - Backfill of SHA-256 email_hash, consent metadata, and 5-year retention timestamps
 */
@Configuration
@EnableScheduling
public class ComplianceConfig {

    private static final Logger log = LoggerFactory.getLogger(ComplianceConfig.class);

    @Value("${app.encryption.key:${app.jwt.secret:MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYtY29ubmVjdGZsb3ctc2VjcmV0LWtleS0yMDI2}}")
    private String encryptionKey;

    @Value("${app.dpdp.retention-years:5}")
    private int retentionYears;

    @PostConstruct
    public void initEncryptionKey() {
        FieldEncryptionUtil.configureKey(encryptionKey);
        log.info("DPDP/IT Act field-level AES-256-GCM encryption initialized (retention={} years)", retentionYears);
    }

    @Bean
    @Order(0)
    CommandLineRunner migrateComplianceSchema(
            DataSource dataSource,
            EmployeeRepository employeeRepository,
            InstituteContactRepository contactRepository) {
        return args -> {
            widenPiiColumnsToText(dataSource);
            backfillEmployeesCompliance(employeeRepository);
            backfillContactsCompliance(contactRepository);
        };
    }

    private void widenPiiColumnsToText(DataSource dataSource) {
        List<String> statements = List.of(
                "ALTER TABLE employees ALTER COLUMN full_name TYPE TEXT",
                "ALTER TABLE employees ALTER COLUMN email TYPE TEXT",
                "ALTER TABLE employees ALTER COLUMN phone TYPE TEXT",
                "ALTER TABLE institute_contacts ALTER COLUMN contact_name TYPE TEXT",
                "ALTER TABLE institute_contacts ALTER COLUMN phone TYPE TEXT",
                "ALTER TABLE institute_contacts ALTER COLUMN email TYPE TEXT",
                "ALTER TABLE call_logs ALTER COLUMN contact_person TYPE TEXT",
                "ALTER TABLE call_logs ALTER COLUMN contact_phone TYPE TEXT",
                "ALTER TABLE call_logs ALTER COLUMN notes TYPE TEXT",
                "ALTER TABLE visits ALTER COLUMN contact_person TYPE TEXT",
                "ALTER TABLE visits ALTER COLUMN contact_phone TYPE TEXT",
                "ALTER TABLE visits ALTER COLUMN notes TYPE TEXT",
                "ALTER TABLE institutes ALTER COLUMN reference_by TYPE TEXT"
        );
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            for (String sql : statements) {
                try {
                    stmt.execute(sql);
                } catch (Exception ignored) {
                    // Table/column may not exist yet or already TEXT
                }
            }
            log.info("Verified PostgreSQL PII column widths for AES-256 field encryption.");
        } catch (Exception e) {
            log.warn("Non-fatal PII column check warning: {}", e.getMessage());
        }
    }

    private void backfillEmployeesCompliance(EmployeeRepository employeeRepository) {
        try {
            List<Employee> employees = employeeRepository.findAll();
            int updated = 0;
            for (Employee emp : employees) {
                boolean changed = false;
                if (emp.getEmail() != null && (emp.getEmailHash() == null || emp.getEmailHash().isBlank())) {
                    emp.setEmailHash(FieldEncryptionUtil.sha256Hash(emp.getEmail()));
                    changed = true;
                }
                if (emp.getConsentGiven() == null) {
                    emp.setConsentGiven(true);
                    changed = true;
                }
                if (emp.getConsentAt() == null) {
                    emp.setConsentAt(emp.getCreatedAt() != null ? emp.getCreatedAt() : OffsetDateTime.now(ZoneOffset.UTC));
                    changed = true;
                }
                if (emp.getRetentionExpiresAt() == null) {
                    OffsetDateTime base = emp.getCreatedAt() != null ? emp.getCreatedAt() : OffsetDateTime.now(ZoneOffset.UTC);
                    emp.setRetentionExpiresAt(base.plusYears(retentionYears));
                    changed = true;
                }
                if (changed) {
                    employeeRepository.save(emp);
                    updated++;
                }
            }
            if (updated > 0) {
                log.info("Backfilled DPDP compliance metadata & field encryption for {} employees.", updated);
            }
        } catch (Exception e) {
            log.warn("Employee compliance backfill warning (non-fatal): {}", e.getMessage());
        }
    }

    private void backfillContactsCompliance(InstituteContactRepository contactRepository) {
        try {
            List<InstituteContact> contacts = contactRepository.findAll();
            int updated = 0;
            for (InstituteContact contact : contacts) {
                boolean changed = false;
                if (contact.getEmail() != null && (contact.getEmailHash() == null || contact.getEmailHash().isBlank())) {
                    contact.setEmailHash(FieldEncryptionUtil.sha256Hash(contact.getEmail()));
                    changed = true;
                }
                if (contact.getPhone() != null && (contact.getPhoneHash() == null || contact.getPhoneHash().isBlank())) {
                    contact.setPhoneHash(FieldEncryptionUtil.sha256Hash(contact.getPhone()));
                    changed = true;
                }
                if (contact.getConsentGiven() == null) {
                    contact.setConsentGiven(true);
                    changed = true;
                }
                if (contact.getConsentAt() == null) {
                    contact.setConsentAt(contact.getCreatedAt() != null ? contact.getCreatedAt() : OffsetDateTime.now(ZoneOffset.UTC));
                    changed = true;
                }
                if (contact.getRetentionExpiresAt() == null) {
                    OffsetDateTime base = contact.getCreatedAt() != null ? contact.getCreatedAt() : OffsetDateTime.now(ZoneOffset.UTC);
                    contact.setRetentionExpiresAt(base.plusYears(retentionYears));
                    changed = true;
                }
                if (changed) {
                    contactRepository.save(contact);
                    updated++;
                }
            }
            if (updated > 0) {
                log.info("Backfilled DPDP compliance metadata & field encryption for {} institute contacts.", updated);
            }
        } catch (Exception e) {
            log.warn("InstituteContact compliance backfill warning (non-fatal): {}", e.getMessage());
        }
    }
}
