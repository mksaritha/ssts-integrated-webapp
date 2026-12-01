package org.sstamilschool.repository;

import org.sstamilschool.model.SstsEnrollmentReason;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsEnrollmentReasonRepository extends JpaRepository<SstsEnrollmentReason, Long> {}
