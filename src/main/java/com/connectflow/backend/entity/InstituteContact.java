package com.connectflow.backend.entity;

import com.connectflow.backend.security.EncryptedStringConverter;
import com.connectflow.backend.security.FieldEncryptionUtil;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "institute_contacts")
public class InstituteContact {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "contact_id")
    private Long contactId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "institute_id", nullable = false)
    private Institute institute;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "contact_name", nullable = false, columnDefinition = "text")
    private String contactName;

    @Column(name = "designation", length = 255)
    private String designation;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "phone", columnDefinition = "text")
    private String phone;

    @Column(name = "phone_hash", length = 64)
    private String phoneHash;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "email", columnDefinition = "text")
    private String email;

    @Column(name = "email_hash", length = 64)
    private String emailHash;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "date_of_birth", columnDefinition = "text")
    private String dateOfBirth;

    @Column(name = "is_primary", nullable = false)
    private Boolean primary = false;

    @Column(name = "notes", columnDefinition = "text")
    private String notes;

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @Column(name = "consent_given")
    private Boolean consentGiven = true;

    @Column(name = "consent_at")
    private OffsetDateTime consentAt;

    @Column(name = "consent_purpose", length = 150)
    private String consentPurpose = "CRM_CUSTOMER_OUTREACH";

    @Column(name = "retention_expires_at")
    private OffsetDateTime retentionExpiresAt;

    @Column(name = "anonymized_at")
    private OffsetDateTime anonymizedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public InstituteContact() {
    }

    public Long getContactId() {
        return contactId;
    }

    public Institute getInstitute() {
        return institute;
    }

    public void setInstitute(Institute institute) {
        this.institute = institute;
    }

    public String getContactName() {
        return contactName;
    }

    public void setContactName(String contactName) {
        this.contactName = contactName;
    }

    public String getDesignation() {
        return designation;
    }

    public void setDesignation(String designation) {
        this.designation = designation;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
        this.phoneHash = FieldEncryptionUtil.sha256Hash(phone);
    }

    public String getPhoneHash() {
        return phoneHash;
    }

    public void setPhoneHash(String phoneHash) {
        this.phoneHash = phoneHash;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
        this.emailHash = FieldEncryptionUtil.sha256Hash(email);
    }

    public String getEmailHash() {
        return emailHash;
    }

    public void setEmailHash(String emailHash) {
        this.emailHash = emailHash;
    }

    public String getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(String dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public Boolean getPrimary() {
        return primary;
    }

    public void setPrimary(Boolean primary) {
        this.primary = primary;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Boolean getActive() {
        return active;
    }

    public void setActive(Boolean active) {
        this.active = active;
    }

    public Boolean getConsentGiven() {
        return consentGiven;
    }

    public void setConsentGiven(Boolean consentGiven) {
        this.consentGiven = consentGiven;
    }

    public OffsetDateTime getConsentAt() {
        return consentAt;
    }

    public void setConsentAt(OffsetDateTime consentAt) {
        this.consentAt = consentAt;
    }

    public String getConsentPurpose() {
        return consentPurpose;
    }

    public void setConsentPurpose(String consentPurpose) {
        this.consentPurpose = consentPurpose;
    }

    public OffsetDateTime getRetentionExpiresAt() {
        return retentionExpiresAt;
    }

    public void setRetentionExpiresAt(OffsetDateTime retentionExpiresAt) {
        this.retentionExpiresAt = retentionExpiresAt;
    }

    public OffsetDateTime getAnonymizedAt() {
        return anonymizedAt;
    }

    public void setAnonymizedAt(OffsetDateTime anonymizedAt) {
        this.anonymizedAt = anonymizedAt;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    @jakarta.persistence.PrePersist
    void setTimestamps() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (email != null && !email.isBlank()) {
            emailHash = FieldEncryptionUtil.sha256Hash(email);
        }
        if (phone != null && !phone.isBlank()) {
            phoneHash = FieldEncryptionUtil.sha256Hash(phone);
        }
        if (consentGiven == null) {
            consentGiven = true;
        }
        if (consentAt == null) {
            consentAt = now;
        }
        if (retentionExpiresAt == null) {
            retentionExpiresAt = createdAt.plusYears(5);
        }
    }

    @jakarta.persistence.PreUpdate
    void updateTimestamp() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
        if (email != null && !email.isBlank()) {
            emailHash = FieldEncryptionUtil.sha256Hash(email);
        }
        if (phone != null && !phone.isBlank()) {
            phoneHash = FieldEncryptionUtil.sha256Hash(phone);
        }
    }
}
