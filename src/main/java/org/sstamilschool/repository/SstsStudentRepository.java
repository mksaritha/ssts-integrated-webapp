package org.sstamilschool.repository;

import java.util.List;

import org.sstamilschool.model.SstsStudent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SstsStudentRepository extends JpaRepository<SstsStudent, Long> {
    List<SstsStudent> findByIsActiveTrueOrderByLastNameAscFirstNameAsc();
}
