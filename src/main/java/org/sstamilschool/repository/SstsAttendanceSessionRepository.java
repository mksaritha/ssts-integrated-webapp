package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAttendanceSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAttendanceSessionRepository extends JpaRepository<SstsAttendanceSession, Long> {}
