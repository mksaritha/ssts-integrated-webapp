package org.sstamilschool.repository;

import org.sstamilschool.model.SstsTestType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SstsTestTypeRepository extends JpaRepository<SstsTestType, Long> {}
