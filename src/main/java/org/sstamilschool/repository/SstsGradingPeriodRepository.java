package org.sstamilschool.repository;

import org.sstamilschool.model.SstsGradingPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsGradingPeriodRepository extends JpaRepository<SstsGradingPeriod, Long> {}
