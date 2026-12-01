package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsAttendanceStatus;
import org.sstamilschool.repository.SstsAttendanceStatusRepository;

/**
 * CRUD for the attendance status lookup: the vocabulary a teacher assigns to a
 * student (present, absent excused/unexcused, tardy, early dismissal, field
 * trip).
 *
 * <p>UNCACHED -- it is a handful of seeded rows read once per form render.
 *
 * <p>{@code code} is the UNIQUE column and is what attendance entries and audit
 * rows key on, so an admin renaming or deactivating a code changes the meaning
 * of historical data. code/label blanks are refused by
 * chk_ssts_attendance_statuses_code_not_blank and _label_not_blank.
 */
@Service
public class AttendanceStatusService {

    private final SstsAttendanceStatusRepository repository;

    public AttendanceStatusService(SstsAttendanceStatusRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SstsAttendanceStatus> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAttendanceStatus> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return repository.findById(id);
    }

    @Transactional
    public SstsAttendanceStatus save(SstsAttendanceStatus status) {
        return repository.save(status);
    }

    /** Refused by the database while attendance entries still reference it. */
    @Transactional
    public boolean deleteById(Long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }
}
