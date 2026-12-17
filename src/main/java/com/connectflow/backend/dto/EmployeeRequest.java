package com.connectflow.backend.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EmployeeRequest(
        @JsonAlias({"full_name", "name"})
        @Size(max = 255) String fullName,
        @Email @Size(max = 255) String email,
        @Pattern(regexp = "^(|[6-9][0-9]{9})$", message = "Enter a 10-digit mobile number")
        @Size(max = 255) String phone,
        @JsonAlias("role_id")
        Long roleId,
        @Size(min = 8, max = 72, message = "Password must be at least 8 characters")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$", message = "Password must contain at least one letter and one number")
        String password,
        @JsonAlias({"is_active", "active"})
        Boolean active) {
}
