package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAttendanceEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAttendanceEntryRepository extends JpaRepository<SstsAttendanceEntry, Long> {}
