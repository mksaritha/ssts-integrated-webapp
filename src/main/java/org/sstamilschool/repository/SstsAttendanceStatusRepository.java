package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAttendanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAttendanceStatusRepository extends JpaRepository<SstsAttendanceStatus, Long> {}
