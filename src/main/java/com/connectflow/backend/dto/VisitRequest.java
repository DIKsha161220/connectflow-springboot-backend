package com.connectflow.backend.dto;

import com.connectflow.backend.enums.VisitStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public record VisitRequest(
        @NotNull Long instituteId,
        Long contactId,
        @NotNull OffsetDateTime visitDatetime,
        @Size(max = 255) String contactPerson,
        @Pattern(regexp = "^(|[6-9][0-9]{9})$", message = "Enter a 10-digit mobile number")
        @Size(max = 255) String contactPhone,
        VisitStatus status,
        @Size(max = 2000) String purpose,
        @Size(max = 2000) String notes) {

    public VisitRequest(
            Long instituteId,
            Long contactId,
            OffsetDateTime visitDatetime,
            String contactPerson,
            String contactPhone,
            String purpose,
            String notes) {
        this(instituteId, contactId, visitDatetime, contactPerson, contactPhone, null, purpose, notes);
    }
}
