package com.connectflow.backend.repository;

import com.connectflow.backend.entity.FollowUp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FollowUpRepository extends JpaRepository<FollowUp, Long> {
    long countByFollowUpStatus(String followUpStatus);

    List<FollowUp> findAllByInstitute_InstituteIdAndFollowUpStatus(Long instituteId, String followUpStatus);
}
