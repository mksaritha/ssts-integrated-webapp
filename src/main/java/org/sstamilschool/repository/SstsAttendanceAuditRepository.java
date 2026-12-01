package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAttendanceAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAttendanceAuditRepository extends JpaRepository<SstsAttendanceAudit, Long> {}
