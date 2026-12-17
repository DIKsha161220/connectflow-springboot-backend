package com.connectflow.backend.controller;

import com.connectflow.backend.dto.ApiResponse;
import com.connectflow.backend.service.DpdpComplianceService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/compliance")
@PreAuthorize("hasRole('ADMINISTRATIVE')")
public class ComplianceController {

    private final DpdpComplianceService complianceService;

    public ComplianceController(DpdpComplianceService complianceService) {
        this.complianceService = complianceService;
    }

    @GetMapping("/status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> status() {
        return ResponseEntity.ok(ApiResponse.success(
                "DPDP Act 2023 & IT Act 2000 compliance status retrieved",
                complianceService.getComplianceStatus()));
    }

    @PostMapping("/contacts/{contactId}/consent")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateConsent(
            @PathVariable Long contactId,
            @RequestBody Map<String, Object> payload) {
        boolean consentGiven = payload == null || !Boolean.FALSE.equals(payload.get("consentGiven"));
        String purpose = payload != null && payload.get("consentPurpose") != null
                ? String.valueOf(payload.get("consentPurpose"))
                : "CRM_CUSTOMER_OUTREACH";
        return ResponseEntity.ok(ApiResponse.success(
                "DPDP consent updated",
                complianceService.updateContactConsent(contactId, consentGiven, purpose)));
    }

    @GetMapping("/contacts/{contactId}/export")
    public ResponseEntity<ApiResponse<Map<String, Object>>> exportContact(@PathVariable Long contactId) {
        return ResponseEntity.ok(ApiResponse.success(
                "DPDP Right-to-Access data export generated",
                complianceService.exportContactData(contactId)));
    }

    @PostMapping("/contacts/{contactId}/erase")
    public ResponseEntity<ApiResponse<Map<String, Object>>> eraseContact(@PathVariable Long contactId) {
        return ResponseEntity.ok(ApiResponse.success(
                "DPDP Right-to-Erasure completed (PII anonymized)",
                complianceService.eraseContactData(contactId)));
    }

    @PostMapping("/retention/run")
    public ResponseEntity<ApiResponse<Map<String, Object>>> runRetention() {
        return ResponseEntity.ok(ApiResponse.success(
                "DPDP 5-year retention enforcement executed",
                complianceService.runRetentionPurge()));
    }
}
