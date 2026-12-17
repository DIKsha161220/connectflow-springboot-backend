package com.connectflow.backend.service.impl;

import com.connectflow.backend.entity.CallLog;
import com.connectflow.backend.entity.Employee;
import com.connectflow.backend.entity.FollowUp;
import com.connectflow.backend.entity.Institute;
import com.connectflow.backend.enums.FollowUpStatus;
import com.connectflow.backend.repository.FollowUpRepository;
import com.connectflow.backend.repository.InstituteRepository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;

/**
 * Shared helper to auto-complete pending follow-ups when a call or visit is recorded
 * and synchronize the institute's next follow-up date.
 */
final class FollowUpAutoHelper {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    private FollowUpAutoHelper() {
    }

    static void syncAfterActivity(
            FollowUpRepository followUpRepository,
            InstituteRepository instituteRepository,
            Institute institute,
            Employee actor,
            CallLog relatedCall,
            OffsetDateTime activityAt,
            OffsetDateTime nextFollowUpAt,
            String nextNotes,
            boolean completeAllPending) {
        if (institute == null || institute.getInstituteId() == null) {
            return;
        }

        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LocalDate activityDate = activityAt != null
                ? activityAt.atZoneSameInstant(BUSINESS_ZONE).toLocalDate()
                : today;
        LocalDate nextDate = nextFollowUpAt != null
                ? nextFollowUpAt.atZoneSameInstant(BUSINESS_ZONE).toLocalDate()
                : null;
        boolean isReschedulingForToday = nextDate != null && nextDate.equals(today);

        List<FollowUp> pendingList = followUpRepository.findAllByInstitute_InstituteIdAndFollowUpStatus(
                institute.getInstituteId(),
                FollowUpStatus.PENDING.getValue());

        OffsetDateTime nowUtc = OffsetDateTime.now(ZoneOffset.UTC);
        FollowUp sameDatePending = null;

        for (FollowUp followUp : pendingList) {
            if (followUp.getScheduledAt() == null) {
                continue;
            }
            LocalDate fDate = followUp.getScheduledAt().atZoneSameInstant(BUSINESS_ZONE).toLocalDate();

            if (nextDate != null && fDate.equals(nextDate)) {
                if (sameDatePending == null) {
                    sameDatePending = followUp;
                }
                continue;
            }

            boolean isOverdue = fDate.isBefore(today);
            boolean isDueTodayToComplete = fDate.equals(today) && !isReschedulingForToday;
            boolean isBeforeNextDate = nextDate != null && fDate.isBefore(nextDate);
            boolean isCoveredByActivity = !fDate.isAfter(activityDate) && !isReschedulingForToday;

            if (completeAllPending || isOverdue || isDueTodayToComplete || isBeforeNextDate || isCoveredByActivity) {
                followUp.setFollowUpStatus(FollowUpStatus.COMPLETED.getValue());
                followUp.setCompletedAt(nowUtc);
                followUp.setCompletedBy(actor);
                followUp.setUpdatedBy(actor);
                followUpRepository.save(followUp);
            }
        }

        if (nextFollowUpAt != null) {
            if (sameDatePending != null) {
                sameDatePending.setScheduledAt(nextFollowUpAt);
                if (actor != null) {
                    sameDatePending.setEmployee(actor);
                    sameDatePending.setUpdatedBy(actor);
                }
                if (relatedCall != null) {
                    sameDatePending.setRelatedCall(relatedCall);
                }
                if (nextNotes != null && !nextNotes.isBlank()) {
                    sameDatePending.setNotes(truncateNotes(nextNotes));
                }
                followUpRepository.save(sameDatePending);
            } else {
                FollowUp followUp = new FollowUp();
                followUp.setInstitute(institute);
                followUp.setEmployee(actor);
                followUp.setCreatedBy(actor);
                followUp.setUpdatedBy(actor);
                followUp.setRelatedCall(relatedCall);
                followUp.setScheduledAt(nextFollowUpAt);
                followUp.setFollowUpStatus(FollowUpStatus.PENDING.getValue());
                followUp.setNotes(truncateNotes(nextNotes));
                followUpRepository.save(followUp);
            }
        }

        // Sync institute.nextFollowUpAt with the earliest remaining pending follow-up
        List<FollowUp> remainingPending = followUpRepository.findAllByInstitute_InstituteIdAndFollowUpStatus(
                institute.getInstituteId(),
                FollowUpStatus.PENDING.getValue());
        OffsetDateTime earliestPending = remainingPending.stream()
                .map(FollowUp::getScheduledAt)
                .filter(dt -> dt != null)
                .min(Comparator.naturalOrder())
                .orElse(null);
        institute.setNextFollowUpAt(earliestPending);
        instituteRepository.save(institute);
    }

    private static String truncateNotes(String notes) {
        if (notes == null) {
            return null;
        }
        return notes.length() > 255 ? notes.substring(0, 255) : notes;
    }
}
