package org.sstamilschool.repository;

import org.sstamilschool.model.SstsSection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsSectionRepository extends JpaRepository<SstsSection, Long> {}
