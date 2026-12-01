package org.sstamilschool.repository;

import org.sstamilschool.model.SstsTruancyRule;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsTruancyRuleRepository extends JpaRepository<SstsTruancyRule, Long> {}
