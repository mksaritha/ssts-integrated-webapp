package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAssignmentCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAssignmentCategoryRepository extends JpaRepository<SstsAssignmentCategory, Long> {}
