package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsAttendanceStatus;
import org.sstamilschool.repository.SstsAttendanceStatusRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for AttendanceStatusService against a mocked
 * SstsAttendanceStatusRepository (no live DB), mirroring RoleAdminServiceTest.
 *
 * <p>The service is a thin pass-through, so what is worth pinning is that it
 * never touches the repository for a null id, and that deleteById reports
 * honestly instead of calling delete on a row that is not there -- the FK from
 * ssts_attendance_entries is what actually refuses a delete in production.
 */
@SpringJUnitConfig(classes = { AttendanceStatusServiceTest.TestConfig.class })
class AttendanceStatusServiceTest {

    @Autowired AttendanceStatusService attendanceStatusService;
    @Autowired SstsAttendanceStatusRepository repository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsAttendanceStatusRepository repository() {
            return mock(SstsAttendanceStatusRepository.class);
        }

        @Bean
        AttendanceStatusService attendanceStatusService(SstsAttendanceStatusRepository repository) {
            return new AttendanceStatusService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(repository);
    }

    @Test void findAllReturnsEveryStatus() {
        List<SstsAttendanceStatus> statuses = List.of(status("present", "Present"), status("tardy", "Tardy"));
        when(repository.findAll()).thenReturn(statuses);

        assertThat(attendanceStatusService.findAll()).containsExactlyElementsOf(statuses);
        verify(repository).findAll();
    }

    @Test void findByIdReturnsTheStatus() {
        SstsAttendanceStatus status = status("present", "Present");
        status.setId(1L);
        when(repository.findById(1L)).thenReturn(Optional.of(status));

        assertThat(attendanceStatusService.findById(1L)).containsSame(status);
        verify(repository).findById(1L);
    }

    @Test void findByIdMissingReturnsEmpty() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThat(attendanceStatusService.findById(99L)).isEmpty();
    }

    @Test void findByIdNullReturnsEmptyWithoutTouchingTheRepository() {
        // A null path variable must not reach the repository: findById(null) is a
        // different query (IS NULL) and would return the wrong row.
        assertThat(attendanceStatusService.findById(null)).isEmpty();
        verify(repository, never()).findById(null);
    }

    @Test void saveReturnsTheSavedStatus() {
        SstsAttendanceStatus status = status("early_dismissal", "Early dismissal");
        when(repository.save(status)).thenReturn(status);

        assertThat(attendanceStatusService.save(status)).isSameAs(status);
        verify(repository).save(status);
    }

    @Test void deleteOfAnExistingStatusDeletesAndReturnsTrue() {
        when(repository.existsById(1L)).thenReturn(true);

        assertThat(attendanceStatusService.deleteById(1L)).isTrue();
        verify(repository).deleteById(1L);
    }

    @Test void deleteOfAMissingStatusReturnsFalseAndNeverDeletes() {
        when(repository.existsById(99L)).thenReturn(false);

        assertThat(attendanceStatusService.deleteById(99L)).isFalse();
        verify(repository, never()).deleteById(99L);
    }

    private static SstsAttendanceStatus status(String code, String label) {
        SstsAttendanceStatus s = new SstsAttendanceStatus();
        s.setCode(code);
        s.setLabel(label);
        return s;
    }
}