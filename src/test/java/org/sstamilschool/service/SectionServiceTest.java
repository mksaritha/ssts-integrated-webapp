package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsSectionRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for SectionService against a mocked SstsSectionRepository (no live DB),
 * mirroring the other admin service tests (e.g. RoleAdminServiceTest).
 *
 * <p>No cache is wired, deliberately: SectionService carries no cache annotations,
 * so there is nothing to clear and nothing an eviction assertion could prove.
 */
@SpringJUnitConfig(classes = { SectionServiceTest.TestConfig.class })
class SectionServiceTest {

    @Autowired SectionService sectionService;
    @Autowired SstsSectionRepository sectionRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsSectionRepository sectionRepository() {
            return mock(SstsSectionRepository.class);
        }

        @Bean
        SectionService sectionService(SstsSectionRepository repository) {
            return new SectionService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(sectionRepository);
    }

    @Test void findAllReturnsEverySection() {
        SstsSection first = section(1L, "B-12", 1);
        SstsSection second = section(2L, "C-04", 2);
        when(sectionRepository.findAll()).thenReturn(List.of(first, second));

        assertThat(sectionService.findAll()).containsExactly(first, second);
        verify(sectionRepository).findAll();
    }

    @Test void findByIdReturnsTheStoredSection() {
        SstsSection stored = section(1L, "B-12", 1);
        when(sectionRepository.findById(1L)).thenReturn(Optional.of(stored));

        assertThat(sectionService.findById(1L)).containsSame(stored);
    }

    @Test void findByIdReturnsEmptyForAnUnknownId() {
        when(sectionRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(sectionService.findById(99L)).isEmpty();
    }

    @Test void findByIdIsNeverCalledForANullId() {
        // A null id short-circuits to empty instead of reaching the repository,
        // which is what keeps a crafted ?id= from turning into a query.
        assertThat(sectionService.findById(null)).isEmpty();

        verify(sectionRepository, never()).findById(any());
    }

    @Test void saveDelegatesToTheRepositoryAndReturnsItsResult() {
        SstsSection section = section(null, "B-12", 1);
        when(sectionRepository.save(section)).thenReturn(section);

        assertThat(sectionService.save(section)).isSameAs(section);
        verify(sectionRepository).save(section);
    }

    @Test void deleteByIdDelegatesToTheRepository() {
        sectionService.deleteById(7L);

        verify(sectionRepository).deleteById(7L);
    }

    private SstsSection section(Long id, String room, int period) {
        SstsCourse course = new SstsCourse();
        course.setId(1L);
        course.setCode("TAM101");
        course.setName("Tamil I");

        SstsUser teacher = new SstsUser();
        teacher.setId(5L);
        teacher.setUserType("staff");
        teacher.setFullName("Ravi Kumar");

        SstsSection section = new SstsSection();
        section.setId(id);
        section.setCourse(course);
        section.setTeacher(teacher);
        section.setRoom(room);
        section.setPeriod(period);
        section.setCapacity(20);
        section.setAcademicYear("2026-2027");
        section.setTerm("Fall");
        section.setIsActive(true);
        return section;
    }
}
