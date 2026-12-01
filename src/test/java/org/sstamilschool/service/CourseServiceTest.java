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
import org.sstamilschool.repository.SstsCourseRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for CourseService against a mocked SstsCourseRepository (no live
 * DB), mirroring the other service tests (e.g. RoleAdminServiceTest).
 *
 * <p>The mock bean is shared across methods because the context is a singleton,
 * so clearInvocations runs in @BeforeEach to keep verify() counts from leaking
 * between tests.
 */
@SpringJUnitConfig(classes = { CourseServiceTest.TestConfig.class })
class CourseServiceTest {

    @Autowired CourseService courseService;
    @Autowired SstsCourseRepository courseRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsCourseRepository courseRepository() {
            return mock(SstsCourseRepository.class);
        }

        @Bean
        CourseService courseService(SstsCourseRepository repository) {
            return new CourseService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(courseRepository);
    }

    @Test void findAllDelegatesToRepository() {
        List<SstsCourse> courses = List.of(course("TAM101"), course("TAM201"));
        when(courseRepository.findAll()).thenReturn(courses);

        assertThat(courseService.findAll()).containsExactlyElementsOf(courses);
        verify(courseRepository).findAll();
    }

    @Test void findAllReturnsEmptyListWhenNoRows() {
        when(courseRepository.findAll()).thenReturn(List.of());
        assertThat(courseService.findAll()).isEmpty();
    }

    @Test void findByIdDelegatesToRepository() {
        SstsCourse course = course("TAM101");
        course.setId(7L);
        when(courseRepository.findById(7L)).thenReturn(Optional.of(course));

        assertThat(courseService.findById(7L)).contains(course);
        verify(courseRepository).findById(7L);
    }

    @Test void findByIdReturnsEmptyForAMissingRow() {
        when(courseRepository.findById(99L)).thenReturn(Optional.empty());
        assertThat(courseService.findById(99L)).isEmpty();
    }

    @Test void findByIdWithNullIdShortCircuitsAndNeverHitsTheRepository() {
        assertThat(courseService.findById(null)).isEmpty();
        verify(courseRepository, never()).findById(any());
    }

    @Test void saveReturnsTheRepositoryResult() {
        SstsCourse saved = course("TAM101");
        saved.setId(1L);
        when(courseRepository.save(any())).thenReturn(saved);

        assertThat(courseService.save(saved)).isSameAs(saved);
        verify(courseRepository).save(saved);
    }

    @Test void deleteByIdDelegatesToRepository() {
        courseService.deleteById(7L);
        verify(courseRepository).deleteById(7L);
    }

    private static SstsCourse course(String code) {
        SstsCourse c = new SstsCourse();
        c.setCode(code);
        c.setName("Introduction to Tamil");
        c.setSubject("Tamil language");
        return c;
    }
}