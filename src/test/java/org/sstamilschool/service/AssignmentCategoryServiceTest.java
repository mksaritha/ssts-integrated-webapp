package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsAssignmentCategory;
import org.sstamilschool.repository.SstsAssignmentCategoryRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for AssignmentCategoryService against a mocked
 * SstsAssignmentCategoryRepository (no live DB), mirroring CourseServiceTest.
 *
 * <p>The mock bean is shared across methods because the context is a singleton,
 * so clearInvocations runs in @BeforeEach to keep verify() counts from leaking
 * between tests.
 */
@SpringJUnitConfig(classes = { AssignmentCategoryServiceTest.TestConfig.class })
class AssignmentCategoryServiceTest {

    @Autowired AssignmentCategoryService assignmentCategoryService;
    @Autowired SstsAssignmentCategoryRepository assignmentCategoryRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsAssignmentCategoryRepository assignmentCategoryRepository() {
            return mock(SstsAssignmentCategoryRepository.class);
        }

        @Bean
        AssignmentCategoryService assignmentCategoryService(SstsAssignmentCategoryRepository repository) {
            return new AssignmentCategoryService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(assignmentCategoryRepository);
    }

    @Test void findAllDelegatesToRepository() {
        List<SstsAssignmentCategory> categories =
                List.of(category("Homework", 1.00d), category("Quiz", 0.50d));
        when(assignmentCategoryRepository.findAll()).thenReturn(categories);

        assertThat(assignmentCategoryService.findAll()).containsExactlyElementsOf(categories);
        verify(assignmentCategoryRepository).findAll();
    }

    @Test void findAllReturnsEmptyListWhenNoRows() {
        when(assignmentCategoryRepository.findAll()).thenReturn(List.of());

        assertThat(assignmentCategoryService.findAll()).isEmpty();
    }

    @Test void findByIdDelegatesToRepository() {
        SstsAssignmentCategory category = category("Homework", 1.00d);
        category.setId(4L);
        when(assignmentCategoryRepository.findById(4L)).thenReturn(Optional.of(category));

        assertThat(assignmentCategoryService.findById(4L)).contains(category);
        verify(assignmentCategoryRepository).findById(4L);
    }

    @Test void findByIdReturnsEmptyForAMissingRow() {
        when(assignmentCategoryRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(assignmentCategoryService.findById(99L)).isEmpty();
    }

    @Test void findByIdWithNullIdShortCircuitsAndNeverHitsTheRepository() {
        assertThat(assignmentCategoryService.findById(null)).isEmpty();
        verify(assignmentCategoryRepository, never()).findById(any());
    }

    @Test void saveReturnsTheRepositoryResult() {
        SstsAssignmentCategory category = category("Homework", 1.00d);
        category.setId(1L);
        when(assignmentCategoryRepository.save(any())).thenReturn(category);

        assertThat(assignmentCategoryService.save(category)).isSameAs(category);
        verify(assignmentCategoryRepository).save(category);
    }

    @Test void deleteByIdDelegatesToRepository() {
        assignmentCategoryService.deleteById(4L);

        verify(assignmentCategoryRepository).deleteById(4L);
    }

    private static SstsAssignmentCategory category(String name, double defaultWeight) {
        SstsAssignmentCategory category = new SstsAssignmentCategory();
        category.setName(name);
        category.setDefaultWeight(defaultWeight);
        category.setIsActive(true);
        return category;
    }
}