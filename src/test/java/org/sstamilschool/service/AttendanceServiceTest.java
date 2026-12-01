package org.sstamilschool.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsAttendanceSession;
import org.sstamilschool.repository.SstsAttendanceAuditRepository;
import org.sstamilschool.repository.SstsAttendanceEntryRepository;
import org.sstamilschool.repository.SstsAttendanceSessionRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for AttendanceService against mocked repositories (no live DB),
 * mirroring the other service tests (e.g. RoleAdminServiceTest).
 *
 * <p>All three repositories are wired even though these tests only exercise the
 * session methods: AttendanceService takes all three in its constructor, and
 * registering only the one under test would not compile.
 *
 * <p>The delete cases matter most here. {@code ssts_attendance_sessions} CASCADEs
 * to its entries and their audit rows, so a delete is deliberately destructive
 * and the "does not exist" branch must not call deleteById at all.
 */
@SpringJUnitConfig(classes = { AttendanceServiceTest.TestConfig.class })
class AttendanceServiceTest {

    @Autowired AttendanceService attendanceService;
    @Autowired SstsAttendanceSessionRepository sessionRepository;
    @Autowired SstsAttendanceEntryRepository entryRepository;
    @Autowired SstsAttendanceAuditRepository auditRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsAttendanceSessionRepository sessionRepository() {
            return mock(SstsAttendanceSessionRepository.class);
        }

        @Bean
        SstsAttendanceEntryRepository entryRepository() {
            return mock(SstsAttendanceEntryRepository.class);
        }

        @Bean
        SstsAttendanceAuditRepository auditRepository() {
            return mock(SstsAttendanceAuditRepository.class);
        }

        @Bean
        AttendanceService attendanceService(SstsAttendanceSessionRepository sessionRepository,
                SstsAttendanceEntryRepository entryRepository,
                SstsAttendanceAuditRepository auditRepository) {
            return new AttendanceService(sessionRepository, entryRepository, auditRepository);
        }
    }

    /** The mocked beans are singletons across test methods, so reset the counts. */
    @BeforeEach
    void setup() {
        clearInvocations(sessionRepository, entryRepository, auditRepository);
    }

    private static SstsAttendanceSession session(Long id, String date) {
        SstsAttendanceSession s = new SstsAttendanceSession();
        s.setId(id);
        s.setSessionDate(LocalDate.parse(date));
        s.setAttendanceMode("daily");
        s.setIsActive(true);
        return s;
    }

    // ------------------------------------------------------------- read

    @Test void findAllSessionsReturnsEverySession() {
        List<SstsAttendanceSession> sessions =
                List.of(session(1L, "2026-10-01"), session(2L, "2026-10-02"));
        when(sessionRepository.findAll()).thenReturn(sessions);

        assertThat(attendanceService.findAllSessions()).containsExactlyElementsOf(sessions);
        verify(sessionRepository).findAll();
    }

    @Test void findAllSessionsReturnsAnEmptyListWhenThereAreNone() {
        when(sessionRepository.findAll()).thenReturn(List.of());
        assertThat(attendanceService.findAllSessions()).isEmpty();
    }

    @Test void findSessionByIdReturnsTheStoredRow() {
        SstsAttendanceSession stored = session(7L, "2026-10-03");
        when(sessionRepository.findById(7L)).thenReturn(Optional.of(stored));

        assertThat(attendanceService.findSessionById(7L)).contains(stored);
        verify(sessionRepository).findById(7L);
    }

    @Test void findSessionByIdIsEmptyForAMissingRow() {
        when(sessionRepository.findById(404L)).thenReturn(Optional.empty());

        assertThat(attendanceService.findSessionById(404L)).isEmpty();
    }

    @Test void findSessionByIdIgnoresANullIdWithoutQuerying() {
        assertThat(attendanceService.findSessionById(null)).isEmpty();
        verify(sessionRepository, never()).findById(any());
    }

    // ------------------------------------------------------------ write

    @Test void saveSessionDelegatesToTheRepositoryAndReturnsItsResult() {
        SstsAttendanceSession form = session(null, "2026-10-04");
        SstsAttendanceSession saved = session(11L, "2026-10-04");
        when(sessionRepository.save(form)).thenReturn(saved);

        assertThat(attendanceService.saveSession(form)).isSameAs(saved);
        verify(sessionRepository).save(form);
    }

    @Test void deleteSessionByIdDeletesTheRowAndReportsTrue() {
        when(sessionRepository.existsById(7L)).thenReturn(true);

        assertThat(attendanceService.deleteSessionById(7L)).isTrue();
        // The service deletes by id (deleteById), not by entity; verify the call
        // the service actually makes.
        verify(sessionRepository).deleteById(7L);
    }

    @Test void deleteSessionByIdReportsFalseAndDeletesNothingForAMissingRow() {
        when(sessionRepository.existsById(404L)).thenReturn(false);

        assertThat(attendanceService.deleteSessionById(404L)).isFalse();
        verify(sessionRepository, never()).deleteById(any());
    }

    @Test void deletingASessionDoesNotTouchTheEntryOrAuditRepositoriesDirectly() {
        // The cascade to entries and audit rows is the DATABASE's job (ON DELETE
        // CASCADE); the service must not issue deletes against those tables
        // itself, or a schema change to the cascade would leave this deleting
        // rows the database already removed.
        when(sessionRepository.existsById(7L)).thenReturn(true);

        attendanceService.deleteSessionById(7L);

        verify(entryRepository, never()).deleteById(any());
        verify(auditRepository, never()).deleteById(any());
    }
}