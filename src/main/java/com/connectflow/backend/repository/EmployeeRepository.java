package com.connectflow.backend.repository;

import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.security.FieldEncryptionUtil;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    Optional<Employee> findByEmailIgnoreCase(String email);

    Optional<Employee> findByEmailHash(String emailHash);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailHash(String emailHash);

    List<Employee> findAllByRetentionExpiresAtBeforeAndAnonymizedAtIsNull(OffsetDateTime cutoff);

    default Optional<Employee> findByEmailSafe(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        String normalized = email.trim().toLowerCase();
        Optional<Employee> byHash = findByEmailHash(FieldEncryptionUtil.sha256Hash(normalized));
        if (byHash.isPresent()) {
            return byHash;
        }
        return findByEmailIgnoreCase(normalized);
    }

    default boolean existsByEmailSafe(String email) {
        if (email == null || email.isBlank()) {
            return false;
        }
        String normalized = email.trim().toLowerCase();
        return existsByEmailHash(FieldEncryptionUtil.sha256Hash(normalized))
                || existsByEmailIgnoreCase(normalized);
    }
}
