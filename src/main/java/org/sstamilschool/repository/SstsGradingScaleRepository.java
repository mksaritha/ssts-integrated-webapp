package org.sstamilschool.repository;

import org.sstamilschool.model.SstsGradingScale;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsGradingScaleRepository extends JpaRepository<SstsGradingScale, Long> {}
