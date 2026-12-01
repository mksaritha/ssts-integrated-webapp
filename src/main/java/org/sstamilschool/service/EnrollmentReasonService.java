package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsEnrollmentReason;
import org.sstamilschool.repository.SstsEnrollmentReasonRepository;

/**
 * CRUD for the enrollment reason lookup: why a student entered or left the
 * school (new enrollment, transfer in, transfer out, withdrawal, graduation).
 *
 * <p>UNCACHED -- a handful of seeded rows read once per form render.
 *
 * <p>Distinct from ssts_enrollment_history.exit_type, which is a separate
 * three-value column on the history row (withdrawal, transfer, graduation).
 * Both are seeded vocabularies and neither is derived from the other.
 *
 * <p>{@code code} is UNIQUE, and the FK from an enrollment history row is
 * ON DELETE SET NULL, so deleting a reason preserves the exit itself.
 */
@Service
public class EnrollmentReasonService {

    private final SstsEnrollmentReasonRepository repository;

    public EnrollmentReasonService(SstsEnrollmentReasonRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SstsEnrollmentReason> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsEnrollmentReason> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return repository.findById(id);
    }

    @Transactional
    public SstsEnrollmentReason save(SstsEnrollmentReason reason) {
        return repository.save(reason);
    }

    @Transactional
    public boolean deleteById(Long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }

    public SstsEnrollmentReason newReason() {
        return new SstsEnrollmentReason();
    }
}
