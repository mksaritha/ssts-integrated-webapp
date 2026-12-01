package org.sstamilschool.repository;

import org.sstamilschool.model.SstsSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsScheduleRepository extends JpaRepository<SstsSchedule, Long> {}
