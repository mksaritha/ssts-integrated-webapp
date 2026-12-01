package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsAssignmentGrade;
import org.sstamilschool.repository.SstsAssignmentGradeRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(classes = { AssignmentGradeServiceTest.TestConfig.class })
class AssignmentGradeServiceTest {

    @Autowired AssignmentGradeService assignmentGradeService;
    @Autowired SstsAssignmentGradeRepository assignmentGradeRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsAssignmentGradeRepository assignmentGradeRepository() {
            return mock(SstsAssignmentGradeRepository.class);
        }

        @Bean
        AssignmentGradeService assignmentGradeService(SstsAssignmentGradeRepository repository) {
            return new AssignmentGradeService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(assignmentGradeRepository);
    }

    @Test void findAllReturnsEveryGrade() {
        List<SstsAssignmentGrade> grades = List.of(new SstsAssignmentGrade(), new SstsAssignmentGrade());
        when(assignmentGradeRepository.findAll()).thenReturn(grades);
        assertThat(assignmentGradeService.findAll()).containsExactlyElementsOf(grades);
        verify(assignmentGradeRepository).findAll();
    }

    @Test void findByIdReturnsTheStoredRow() {
        SstsAssignmentGrade grade = new SstsAssignmentGrade();
        grade.setId(1L);
        when(assignmentGradeRepository.findById(1L)).thenReturn(Optional.of(grade));
        assertThat(assignmentGradeService.findById(1L)).contains(grade);
    }

    @Test void findByIdWithNullReturnsEmpty() {
        assertThat(assignmentGradeService.findById(null)).isEmpty();
    }

    @Test void findByIdWithMissingIdReturnsEmpty() {
        when(assignmentGradeRepository.findById(99L)).thenReturn(Optional.empty());
        assertThat(assignmentGradeService.findById(99L)).isEmpty();
    }

    @Test void savePersistsTheGrade() {
        SstsAssignmentGrade grade = new SstsAssignmentGrade();
        when(assignmentGradeRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        SstsAssignmentGrade saved = assignmentGradeService.save(grade);
        assertThat(saved).isSameAs(grade);
        verify(assignmentGradeRepository).save(grade);
    }

    @Test void deleteByIdRemovesTheRow() {
        assignmentGradeService.deleteById(1L);
        verify(assignmentGradeRepository).deleteById(1L);
    }
}
