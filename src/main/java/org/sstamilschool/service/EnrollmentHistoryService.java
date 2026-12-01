package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsEnrollmentHistory;
import org.sstamilschool.repository.SstsEnrollmentHistoryRepository;

/**
 * CRUD for ssts_enrollment_history: one row per enrollment spell, tracking
 * entry date, exit date/reason/type and the previous school.
 *
 * <p>UNCACHED -- administrative state read once per page view, and a student
 * has few enough spells that the whole table is a handful of rows.
 *
 * <p>The student FK is ON DELETE RESTRICT, so deleting a row with enrolled
 * students is refused by the database. exit_reason_id is nullable (an active
 * student has not exited yet) and ON DELETE SET NULL; chk_ssts_enrollment_history
 * _exit_dates and _exit_type guard the date ordering and the exit_type
 * vocabulary.
 */
@Service
public class EnrollmentHistoryService {

    private final SstsEnrollmentHistoryRepository repository;

    public EnrollmentHistoryService(SstsEnrollmentHistoryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SstsEnrollmentHistory> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsEnrollmentHistory> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return repository.findById(id);
    }

    @Transactional
    public SstsEnrollmentHistory save(SstsEnrollmentHistory enrollmentHistory) {
        return repository.save(enrollmentHistory);
    }

    @Transactional
    public boolean deleteById(Long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }
}
