package org.sstamilschool.repository;

import org.sstamilschool.model.SstsTestScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsTestScoreRepository extends JpaRepository<SstsTestScore, Long> {}
