package org.sstamilschool.repository;

import org.sstamilschool.model.SstsGrade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsGradeRepository extends JpaRepository<SstsGrade, Long> {
}
