package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAttendanceReason;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAttendanceReasonRepository extends JpaRepository<SstsAttendanceReason, Long> {}
