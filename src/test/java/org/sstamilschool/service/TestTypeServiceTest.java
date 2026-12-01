package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.sstamilschool.model.SstsTestType;
import org.sstamilschool.repository.SstsTestTypeRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Plain Mockito test for TestTypeService -- no Spring context, because the
 * service is uncached and touches no collaborators beyond its repository.
 *
 * <p>Everything here is a thin pass-through, asserted so the delegation cannot
 * silently change shape: the four methods are the entire contract, and the
 * repository is the only thing that decides what a missing id or a rejected
 * save does. The null-id guard on findById is the one piece of real logic -- it
 * short-circuits so a null never reaches the repository proxy -- so it is
 * pinned explicitly.
 */
@ExtendWith(MockitoExtension.class)
class TestTypeServiceTest {

    @Mock SstsTestTypeRepository repository;

    @InjectMocks TestTypeService service;

    private SstsTestType testType(Long id, String name) {
        SstsTestType testType = new SstsTestType();
        testType.setId(id);
        testType.setName(name);
        testType.setDescription("Description of " + name);
        testType.setIsActive(true);
        return testType;
    }

    @Test void findAllReturnsEveryTestType() {
        List<SstsTestType> testTypes = List.of(testType(1L, "SAT"), testType(2L, "ACT"));
        when(repository.findAll()).thenReturn(testTypes);

        assertThat(service.findAll()).containsExactlyElementsOf(testTypes);
        verify(repository).findAll();
    }

    @Test void findByIdReturnsTheTestType() {
        SstsTestType stored = testType(1L, "SAT");
        when(repository.findById(1L)).thenReturn(Optional.of(stored));

        assertThat(service.findById(1L)).containsSame(stored);
    }

    @Test void findByIdReturnsEmptyForAnUnknownId() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThat(service.findById(99L)).isEmpty();
    }

    @Test void findByIdWithNullIdIsEmptyAndNeverReachesTheRepository() {
        assertThat(service.findById(null)).isEmpty();

        verify(repository, never()).findById(null);
    }

    @Test void saveDelegatesToTheRepository() {
        SstsTestType testType = testType(1L, "SAT");
        when(repository.save(testType)).thenReturn(testType);

        assertThat(service.save(testType)).isSameAs(testType);
        verify(repository).save(testType);
    }

    @Test void deleteByIdDelegatesToTheRepository() {
        service.deleteById(1L);

        verify(repository).deleteById(1L);
    }
}