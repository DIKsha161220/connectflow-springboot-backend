package com.connectflow.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record InstituteContactRequest(
        @NotNull Long instituteId,
        @NotBlank @Size(max = 255) String contactName,
        @Size(max = 255) String designation,
        @Pattern(regexp = "^(|[6-9][0-9]{9})$", message = "Enter a 10-digit mobile number")
        @Size(max = 255) String phone,
        @Email @Size(max = 255) String email,
        Boolean primary,
        @Size(max = 2000) String notes,
        Boolean active) {
}
