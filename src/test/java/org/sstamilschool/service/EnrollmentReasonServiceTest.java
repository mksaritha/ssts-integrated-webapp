package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsEnrollmentReason;
import org.sstamilschool.repository.SstsEnrollmentReasonRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(classes = { EnrollmentReasonServiceTest.TestConfig.class })
class EnrollmentReasonServiceTest {

    @Autowired EnrollmentReasonService enrollmentReasonService;
    @Autowired SstsEnrollmentReasonRepository enrollmentReasonRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsEnrollmentReasonRepository enrollmentReasonRepository() {
            return mock(SstsEnrollmentReasonRepository.class);
        }

        @Bean
        EnrollmentReasonService enrollmentReasonService(SstsEnrollmentReasonRepository repository) {
            return new EnrollmentReasonService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(enrollmentReasonRepository);
    }

    @Test void findAllReturnsAll() {
        List<SstsEnrollmentReason> reasons = List.of(reason("new_enrollment"), reason("transfer_in"));
        when(enrollmentReasonRepository.findAll()).thenReturn(reasons);

        assertThat(enrollmentReasonService.findAll()).containsExactlyElementsOf(reasons);
        verify(enrollmentReasonRepository).findAll();
    }

    @Test void findByIdReturnsPresent() {
        SstsEnrollmentReason reason = reason("new_enrollment");
        reason.setId(1L);
        when(enrollmentReasonRepository.findById(1L)).thenReturn(Optional.of(reason));

        assertThat(enrollmentReasonService.findById(1L)).contains(reason);
    }

    @Test void findByIdReturnsEmptyForNull() {
        assertThat(enrollmentReasonService.findById(null)).isEmpty();
    }

    @Test void findByIdReturnsEmptyForMissing() {
        when(enrollmentReasonRepository.findById(99L)).thenReturn(Optional.empty());
        assertThat(enrollmentReasonService.findById(99L)).isEmpty();
    }

    @Test void savePersistsReason() {
        SstsEnrollmentReason reason = reason("withdrawal");
        when(enrollmentReasonRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SstsEnrollmentReason saved = enrollmentReasonService.save(reason);

        assertThat(saved).isSameAs(reason);
        verify(enrollmentReasonRepository).save(reason);
    }

    @Test void deleteByIdReturnsTrueWhenPresent() {
        when(enrollmentReasonRepository.existsById(1L)).thenReturn(true);

        assertThat(enrollmentReasonService.deleteById(1L)).isTrue();
        verify(enrollmentReasonRepository).deleteById(1L);
    }

    @Test void deleteByIdReturnsFalseWhenMissing() {
        when(enrollmentReasonRepository.existsById(99L)).thenReturn(false);

        assertThat(enrollmentReasonService.deleteById(99L)).isFalse();
        verify(enrollmentReasonRepository, org.mockito.Mockito.never()).deleteById(99L);
    }

    private static SstsEnrollmentReason reason(String code) {
        SstsEnrollmentReason r = new SstsEnrollmentReason();
        r.setCode(code);
        r.setLabel("Label for " + code);
        r.setIsActive(true);
        return r;
    }
}
