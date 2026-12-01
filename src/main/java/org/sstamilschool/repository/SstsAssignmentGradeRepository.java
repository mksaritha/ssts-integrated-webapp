package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAssignmentGrade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAssignmentGradeRepository extends JpaRepository<SstsAssignmentGrade, Long> {}
