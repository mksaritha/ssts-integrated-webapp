package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsClassroom;
import org.sstamilschool.model.SstsLocation;
import org.sstamilschool.repository.SstsClassroomRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for ClassroomService against a mocked SstsClassroomRepository (no
 * live DB), matching the other service tests. The service is a thin pass-through
 * to the repository, so each test pins the delegation rather than any behaviour
 * of its own -- including the two guard clauses findById adds (a null id never
 * reaches the repository, so a null-id caller cannot load an arbitrary row).
 */
@SpringJUnitConfig(classes = { ClassroomServiceTest.TestConfig.class })
class ClassroomServiceTest {

    @Autowired ClassroomService classroomService;
    @Autowired SstsClassroomRepository classroomRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsClassroomRepository classroomRepository() {
            return mock(SstsClassroomRepository.class);
        }

        @Bean
        ClassroomService classroomService(SstsClassroomRepository repository) {
            return new ClassroomService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(classroomRepository);
    }

    @Test void findAllReturnsEveryClassroom() {
        List<SstsClassroom> classrooms = List.of(classroom("Room 1", 24, location(1L, "Dunwoody Campus")),
                classroom("Room 2", 16, location(1L, "Dunwoody Campus")));
        when(classroomRepository.findAll()).thenReturn(classrooms);

        assertThat(classroomService.findAll()).containsExactlyElementsOf(classrooms);
        verify(classroomRepository).findAll();
    }

    @Test void findAllReturnsEmptyListWhenThereAreNoClassrooms() {
        when(classroomRepository.findAll()).thenReturn(List.of());
        assertThat(classroomService.findAll()).isEmpty();
    }

    @Test void findByIdReturnsTheStoredClassroom() {
        SstsClassroom existing = classroom("Room 1", 24, location(1L, "Dunwoody Campus"));
        existing.setId(7L);
        when(classroomRepository.findById(7L)).thenReturn(Optional.of(existing));

        assertThat(classroomService.findById(7L)).contains(existing);
        verify(classroomRepository).findById(7L);
    }

    @Test void findByIdReturnsEmptyForAMissingId() {
        when(classroomRepository.findById(99L)).thenReturn(Optional.empty());
        assertThat(classroomService.findById(99L)).isEmpty();
    }

    @Test void findByIdShortCircuitsOnANullId() {
        // A null id must never reach the repository: JpaRepository.findById
        // throws IllegalArgumentException, which would surface as a 500.
        assertThat(classroomService.findById(null)).isEmpty();
        verify(classroomRepository, never()).findById(any());
    }

    @Test void saveReturnsTheSavedClassroom() {
        SstsClassroom newClassroom = classroom("Room 1", 24, location(1L, "Dunwoody Campus"));
        when(classroomRepository.save(newClassroom)).thenReturn(newClassroom);

        assertThat(classroomService.save(newClassroom)).isSameAs(newClassroom);
        verify(classroomRepository).save(newClassroom);
    }

    @Test void deleteByIdDelegatesToTheRepository() {
        classroomService.deleteById(7L);
        verify(classroomRepository).deleteById(7L);
    }

    @Test void deleteByIdOfAnAlreadyAbsentIdStillDelegates() {
        // deleteById is void and the repository treats a missing row as a no-op,
        // so there is no "not found" result to report here; the controller
        // pre-checks with findById when it needs to say so.
        classroomService.deleteById(99L);
        verify(classroomRepository).deleteById(99L);
    }

    private static SstsLocation location(Long id, String name) {
        SstsLocation location = new SstsLocation();
        location.setId(id);
        location.setName(name);
        return location;
    }

    private static SstsClassroom classroom(String name, int size, SstsLocation location) {
        SstsClassroom classroom = new SstsClassroom();
        classroom.setName(name);
        classroom.setSize(size);
        classroom.setLocation(location);
        classroom.setIsActive(true);
        return classroom;
    }
}