package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsAttendanceReason;
import org.sstamilschool.repository.SstsAttendanceReasonRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for AttendanceReasonService against a mocked
 * SstsAttendanceReasonRepository (no live DB), mirroring the other admin
 * service tests (e.g. RoleAdminServiceTest).
 *
 * <p>The service is a thin pass-through, so these tests pin the two decisions it
 * actually makes: findById(null) never reaches the repository (a null id is not
 * "no row", it is a programming error, and Spring Data would hand it to
 * EntityManager), and deleteById pre-checks existence so a missing row reports
 * false instead of raising.
 */
@SpringJUnitConfig(classes = { AttendanceReasonServiceTest.TestConfig.class })
class AttendanceReasonServiceTest {

    @Autowired AttendanceReasonService attendanceReasonService;
    @Autowired SstsAttendanceReasonRepository attendanceReasonRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsAttendanceReasonRepository attendanceReasonRepository() {
            return mock(SstsAttendanceReasonRepository.class);
        }

        @Bean
        AttendanceReasonService attendanceReasonService(SstsAttendanceReasonRepository repository) {
            return new AttendanceReasonService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(attendanceReasonRepository);
    }

    @Test void findAllReturnsEveryRow() {
        List<SstsAttendanceReason> reasons = List.of(reason("illness"), reason("vacation"));
        when(attendanceReasonRepository.findAll()).thenReturn(reasons);

        assertThat(attendanceReasonService.findAll()).containsExactlyElementsOf(reasons);
        verify(attendanceReasonRepository).findAll();
    }

    @Test void findByIdReturnsTheRow() {
        SstsAttendanceReason illness = reason("illness");
        when(attendanceReasonRepository.findById(1L)).thenReturn(Optional.of(illness));

        assertThat(attendanceReasonService.findById(1L)).contains(illness);
    }

    @Test void findByIdReturnsEmptyForAMissingRow() {
        when(attendanceReasonRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(attendanceReasonService.findById(99L)).isEmpty();
    }

    @Test void findByIdNeverReachesTheRepositoryForANullId() {
        assertThat(attendanceReasonService.findById(null)).isEmpty();
        verify(attendanceReasonRepository, never()).findById(any());
    }

    @Test void saveReturnsWhatTheRepositorySaved() {
        SstsAttendanceReason illness = reason("illness");
        when(attendanceReasonRepository.save(illness)).thenReturn(illness);

        assertThat(attendanceReasonService.save(illness)).isSameAs(illness);
        verify(attendanceReasonRepository).save(illness);
    }

    @Test void deleteByIdDeletesAndReportsTrue() {
        when(attendanceReasonRepository.existsById(1L)).thenReturn(true);

        assertThat(attendanceReasonService.deleteById(1L)).isTrue();
        verify(attendanceReasonRepository).deleteById(1L);
    }

    @Test void deleteByIdReportsFalseAndDeletesNothingForAMissingRow() {
        when(attendanceReasonRepository.existsById(99L)).thenReturn(false);

        assertThat(attendanceReasonService.deleteById(99L)).isFalse();
        verify(attendanceReasonRepository, never()).deleteById(any());
    }

    private static SstsAttendanceReason reason(String code) {
        SstsAttendanceReason r = new SstsAttendanceReason();
        r.setCode(code);
        r.setLabel("A reason");
        r.setIsActive(true);
        return r;
    }
}