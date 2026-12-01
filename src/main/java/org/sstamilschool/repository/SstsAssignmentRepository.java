package org.sstamilschool.repository;

import org.sstamilschool.model.SstsAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsAssignmentRepository extends JpaRepository<SstsAssignment, Long> {}
