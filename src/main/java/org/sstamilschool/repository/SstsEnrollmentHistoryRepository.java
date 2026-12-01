package org.sstamilschool.repository;

import org.sstamilschool.model.SstsEnrollmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsEnrollmentHistoryRepository extends JpaRepository<SstsEnrollmentHistory, Long> {}
