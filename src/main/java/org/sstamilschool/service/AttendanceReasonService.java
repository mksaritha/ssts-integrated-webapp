package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsAttendanceReason;
import org.sstamilschool.repository.SstsAttendanceReasonRepository;

/**
 * CRUD for the attendance reason lookup: why an absence or tardy happened
 * (illness, vacation, medical, religious, family emergency, other).
 *
 * <p>UNCACHED -- a handful of seeded rows read once per form render.
 *
 * <p>{@code code} is UNIQUE, and the FK from an attendance entry is
 * ON DELETE SET NULL, so deleting a reason keeps the attendance history and
 * drops only the reason -- unlike a status, which is RESTRICT.
 */
@Service
public class AttendanceReasonService {

    private final SstsAttendanceReasonRepository repository;

    public AttendanceReasonService(SstsAttendanceReasonRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SstsAttendanceReason> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAttendanceReason> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return repository.findById(id);
    }

    @Transactional
    public SstsAttendanceReason save(SstsAttendanceReason reason) {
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
}
