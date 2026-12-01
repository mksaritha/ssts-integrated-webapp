package org.sstamilschool.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsAssignment;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsAssignmentCategory;
import org.sstamilschool.repository.SstsAssignmentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for AssignmentService against a mocked SstsAssignmentRepository (no live DB),
 * mirroring the other admin service tests (e.g. RoleAdminServiceTest).
 */
@SpringJUnitConfig(classes = { AssignmentServiceTest.TestConfig.class })
class AssignmentServiceTest {

    @Autowired AssignmentService assignmentService;
    @Autowired SstsAssignmentRepository assignmentRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsAssignmentRepository assignmentRepository() {
            return mock(SstsAssignmentRepository.class);
        }

        @Bean
        AssignmentService assignmentService(SstsAssignmentRepository repository) {
            return new AssignmentService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(assignmentRepository);
    }

    @Test void findAllDelegatesToRepository() {
        SstsSection section = section("Math 101");
        section.setId(1L);
        SstsAssignmentCategory category = category("Homework");
        category.setId(1L);

        SstsAssignment a1 = assignment(section, category, "HW 1");
        a1.setId(1L);
        SstsAssignment a2 = assignment(section, category, "HW 2");
        a2.setId(2L);

        when(assignmentRepository.findAll()).thenReturn(List.of(a1, a2));

        List<SstsAssignment> result = assignmentService.findAll();

        assertThat(result).containsExactly(a1, a2);
        verify(assignmentRepository).findAll();
    }

    @Test void findByIdReturnsOptional() {
        SstsSection section = section("Math 101");
        section.setId(1L);
        SstsAssignmentCategory category = category("Homework");
        category.setId(1L);

        SstsAssignment assignment = assignment(section, category, "HW 1");
        assignment.setId(1L);

        when(assignmentRepository.findById(1L)).thenReturn(Optional.of(assignment));

        Optional<SstsAssignment> result = assignmentService.findById(1L);

        assertThat(result).isPresent().contains(assignment);
        verify(assignmentRepository).findById(1L);
    }

    @Test void findByIdNullReturnsEmpty() {
        Optional<SstsAssignment> result = assignmentService.findById(null);
        assertThat(result).isEmpty();
        verify(assignmentRepository, never()).findById(any());
    }

    @Test void findByIdNotFoundReturnsEmpty() {
        when(assignmentRepository.findById(99L)).thenReturn(Optional.empty());

        Optional<SstsAssignment> result = assignmentService.findById(99L);

        assertThat(result).isEmpty();
        verify(assignmentRepository).findById(99L);
    }

    @Test void savePersistsAndReturnsAssignment() {
        SstsSection section = section("Math 101");
        section.setId(1L);
        SstsAssignmentCategory category = category("Homework");
        category.setId(1L);

        SstsAssignment assignment = assignment(section, category, "HW 1");
        when(assignmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SstsAssignment saved = assignmentService.save(assignment);

        assertThat(saved).isSameAs(assignment);
        verify(assignmentRepository).save(assignment);
    }

    @Test void deleteByIdDelegatesToRepository() {
        assignmentService.deleteById(1L);
        verify(assignmentRepository).deleteById(1L);
    }

    private static SstsSection section(String room) {
        SstsSection s = new SstsSection();
        s.setRoom(room);
        return s;
    }

    private static SstsAssignmentCategory category(String name) {
        SstsAssignmentCategory c = new SstsAssignmentCategory();
        c.setName(name);
        return c;
    }

    private static SstsAssignment assignment(SstsSection section, SstsAssignmentCategory category, String title) {
        SstsAssignment a = new SstsAssignment();
        a.setSection(section);
        a.setTitle(title);
        a.setDescription("Description for " + title);
        a.setDueDate(LocalDateTime.now().plusDays(7));
        a.setMaxPoints(100.0);
        a.setCategory(category);
        a.setWeight(1.0);
        a.setIsPublished(false);
        return a;
    }
}