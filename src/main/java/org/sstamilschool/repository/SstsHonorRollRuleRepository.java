package org.sstamilschool.repository;

import org.sstamilschool.model.SstsHonorRollRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsHonorRollRuleRepository extends JpaRepository<SstsHonorRollRule, Long> {}
