package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsDoctor;
import org.sstamilschool.repository.SstsDoctorRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for DoctorService against a mocked SstsDoctorRepository (no live DB),
 * mirroring the other service tests (e.g. RoleAdminServiceTest).
 *
 * <p>clearInvocations in @BeforeEach because the mock repository is a singleton
 * bean for the whole context: without it, verification counts leak between tests.
 */
@SpringJUnitConfig(classes = { DoctorServiceTest.TestConfig.class })
class DoctorServiceTest {

    @Autowired DoctorService doctorService;
    @Autowired SstsDoctorRepository doctorRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsDoctorRepository doctorRepository() {
            return mock(SstsDoctorRepository.class);
        }

        @Bean
        DoctorService doctorService(SstsDoctorRepository repository) {
            return new DoctorService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(doctorRepository);
    }

    private SstsDoctor doctor(String name, String phone) {
        SstsDoctor doctor = new SstsDoctor();
        doctor.setName(name);
        doctor.setPhone(phone);
        return doctor;
    }

    @Test void findAllReturnsEveryDoctor() {
        SstsDoctor first = doctor("Dr. Meenakshi Raman", "+1 678-555-0142");
        SstsDoctor second = doctor("Dr. Karthik Subramanyam", "678-555-0199");
        when(doctorRepository.findAll()).thenReturn(List.of(first, second));

        List<SstsDoctor> found = doctorService.findAll();

        assertThat(found).hasSize(2).extracting(SstsDoctor::getName)
                .containsExactly("Dr. Meenakshi Raman", "Dr. Karthik Subramanyam");
        verify(doctorRepository).findAll();
    }

    @Test void findAllIsEmptyWhenTheRosterIsEmpty() {
        when(doctorRepository.findAll()).thenReturn(List.of());

        assertThat(doctorService.findAll()).isEmpty();
    }

    @Test void findByIdReturnsTheStoredRow() {
        SstsDoctor stored = doctor("Dr. Meenakshi Raman", "+1 678-555-0142");
        when(doctorRepository.findById(7L)).thenReturn(Optional.of(stored));

        Optional<SstsDoctor> found = doctorService.findById(7L);

        assertThat(found).containsSame(stored);
        verify(doctorRepository).findById(7L);
    }

    @Test void findByIdIsEmptyForAnUnknownId() {
        when(doctorRepository.findById(404L)).thenReturn(Optional.empty());

        assertThat(doctorService.findById(404L)).isEmpty();
    }

    @Test void findByIdWithNullNeverTouchesTheRepository() {
        // Guards the null path so a crafted /superadmin/doctors//edit cannot turn
        // into an IllegalArgumentException from findById.
        assertThat(doctorService.findById(null)).isEmpty();
        verify(doctorRepository, org.mockito.Mockito.never()).findById(any());
    }

    @Test void saveDelegatesToTheRepository() {
        SstsDoctor doctor = doctor("Dr. Meenakshi Raman", "+1 678-555-0142");
        SstsDoctor saved = doctor("Dr. Meenakshi Raman", "+1 678-555-0142");
        saved.setId(1L);
        when(doctorRepository.save(doctor)).thenReturn(saved);

        assertThat(doctorService.save(doctor)).isSameAs(saved);
        verify(doctorRepository).save(doctor);
    }

    @Test void saveReturnsTheRepositoryResultForAnUpdate() {
        SstsDoctor stored = doctor("Dr. Karthik Subramanyam", "678-555-0199");
        stored.setId(3L);
        stored.setIsActive(false);
        when(doctorRepository.save(stored)).thenReturn(stored);

        SstsDoctor result = doctorService.save(stored);

        assertThat(result.getId()).isEqualTo(3L);
        assertThat(result.isIsActive()).isFalse();
        verify(doctorRepository).save(stored);
    }

    @Test void deleteByIdDelegatesToTheRepository() {
        doctorService.deleteById(7L);

        verify(doctorRepository).deleteById(7L);
    }
}