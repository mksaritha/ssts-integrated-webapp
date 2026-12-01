package org.sstamilschool.repository;

import org.sstamilschool.model.SstsCourse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsCourseRepository extends JpaRepository<SstsCourse, Long> {}
