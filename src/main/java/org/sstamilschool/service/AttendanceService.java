package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.sstamilschool.model.SstsAttendanceAudit;
import org.sstamilschool.model.SstsAttendanceEntry;
import org.sstamilschool.model.SstsAttendanceSession;
import org.sstamilschool.repository.SstsAttendanceAuditRepository;
import org.sstamilschool.repository.SstsAttendanceEntryRepository;
import org.sstamilschool.repository.SstsAttendanceSessionRepository;

/**
 * CRUD for the three attendance tables: sessions (one per section per date),
 * entries (the actual mark per student) and the audit log of every edit.
 *
 * <p>They live in one service because they are one unit of work -- an entry is
 * meaningless without its session, and an audit row is meaningless without its
 * entry -- so callers get the whole set without having to know the split.
 *
 * <p>UNCACHED, unlike the team/calendar/donor caches: attendance is
 * correctness-critical state a teacher enters during a lesson, and a TTL
 * staleness window is not acceptable.
 *
 * <p>Deleting a session CASCADEs to its entries and their audit rows
 * (ON DELETE CASCADE in schema.sql); the other two directions are RESTRICT or
 * SET NULL, so a delete of a status or a student can still be refused by the
 * database.
 */
@Service
public class AttendanceService {

    private final SstsAttendanceSessionRepository sessionRepository;
    private final SstsAttendanceEntryRepository entryRepository;
    private final SstsAttendanceAuditRepository auditRepository;

    public AttendanceService(SstsAttendanceSessionRepository sessionRepository,
            SstsAttendanceEntryRepository entryRepository,
            SstsAttendanceAuditRepository auditRepository) {
        this.sessionRepository = sessionRepository;
        this.entryRepository = entryRepository;
        this.auditRepository = auditRepository;
    }

    // --- sessions ---

    @Transactional(readOnly = true)
    public List<SstsAttendanceSession> findAllSessions() {
        return sessionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAttendanceSession> findSessionById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return sessionRepository.findById(id);
    }

    @Transactional
    public SstsAttendanceSession saveSession(SstsAttendanceSession session) {
        return sessionRepository.save(session);
    }

    /** Deletes the session and, by cascade, its entries and audit rows. */
    @Transactional
    public boolean deleteSessionById(Long id) {
        if (!sessionRepository.existsById(id)) {
            return false;
        }
        sessionRepository.deleteById(id);
        return true;
    }

    // --- entries ---

    @Transactional(readOnly = true)
    public List<SstsAttendanceEntry> findAllEntries() {
        return entryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAttendanceEntry> findEntryById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return entryRepository.findById(id);
    }

    @Transactional
    public SstsAttendanceEntry saveEntry(SstsAttendanceEntry entry) {
        return entryRepository.save(entry);
    }

    @Transactional
    public boolean deleteEntryById(Long id) {
        if (!entryRepository.existsById(id)) {
            return false;
        }
        entryRepository.deleteById(id);
        return true;
    }

    // --- audit ---

    @Transactional(readOnly = true)
    public List<SstsAttendanceAudit> findAllAudits() {
        return auditRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Optional<SstsAttendanceAudit> findAuditById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return auditRepository.findById(id);
    }

    @Transactional
    public SstsAttendanceAudit saveAudit(SstsAttendanceAudit audit) {
        return auditRepository.save(audit);
    }

    /**
     * The audit table is an append-only log, so this exists only for correcting
     * a row in error; the normal path writes and never deletes.
     */
    @Transactional
    public boolean deleteAuditById(Long id) {
        if (!auditRepository.existsById(id)) {
            return false;
        }
        auditRepository.deleteById(id);
        return true;
    }
}
