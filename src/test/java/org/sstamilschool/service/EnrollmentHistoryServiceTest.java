package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.sstamilschool.model.SstsEnrollmentHistory;
import org.sstamilschool.model.SstsEnrollmentReason;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.repository.SstsEnrollmentHistoryRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Plain Mockito test for EnrollmentHistoryService -- no Spring context, because
 * the service is uncached and touches no collaborators beyond its repository.
 *
 * <p>deleteById is the case worth pinning: it check-then-acts on existsById and
 * reports a missing row by returning false WITHOUT calling deleteById on the
 * repository, so a delete request for a row that is not there is a no-op rather
 * than a second delete. The null-id guards matter too -- findById(null) would
 * otherwise throw from the repository proxy.
 */
@ExtendWith(MockitoExtension.class)
class EnrollmentHistoryServiceTest {

    @Mock SstsEnrollmentHistoryRepository repository;

    @InjectMocks EnrollmentHistoryService service;

    private SstsStudent student() {
        SstsStudent student = new SstsStudent();
        student.setId(7L);
        student.setFirstName("Meena");
        student.setLastName("Kumaran");
        return student;
    }

    private SstsEnrollmentHistory history(Long id, String exitType) {
        SstsEnrollmentHistory history = new SstsEnrollmentHistory();
        history.setId(id);
        history.setStudent(student());
        history.setEntryDate(java.time.LocalDate.of(2026, 8, 15));
        history.setExitType(exitType);
        return history;
    }

    @Test void findAllReturnsEveryRow() {
        List<SstsEnrollmentHistory> rows = List.of(history(1L, null), history(2L, "transfer"));
        when(repository.findAll()).thenReturn(rows);

        assertThat(service.findAll()).containsExactlyElementsOf(rows);
        verify(repository).findAll();
    }

    @Test void findAllReturnsAnEmptyListWhenThereAreNoRows() {
        when(repository.findAll()).thenReturn(List.of());

        assertThat(service.findAll()).isEmpty();
    }

    @Test void findByIdReturnsTheRow() {
        SstsEnrollmentHistory row = history(1L, null);
        when(repository.findById(1L)).thenReturn(Optional.of(row));

        assertThat(service.findById(1L)).contains(row);
        verify(repository).findById(1L);
    }

    @Test void findByIdReturnsEmptyForAMissingRow() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThat(service.findById(99L)).isEmpty();
    }

    @Test void findByIdOfANullIdReturnsEmptyWithoutTouchingTheRepository() {
        // A null id would make the repository proxy throw rather than return an
        // empty Optional, so the guard short-circuits before the call.
        assertThat(service.findById(null)).isEmpty();
        verify(repository, never()).findById(null);
    }

    @Test void saveDelegatesToTheRepositoryAndReturnsItsResult() {
        SstsEnrollmentHistory row = history(1L, "graduation");
        when(repository.save(row)).thenReturn(row);

        assertThat(service.save(row)).isSameAs(row);
        verify(repository).save(row);
    }

    @Test void deleteByIdDeletesTheRowAndReportsSuccess() {
        when(repository.existsById(1L)).thenReturn(true);

        assertThat(service.deleteById(1L)).isTrue();
        verify(repository).deleteById(1L);
    }

    @Test void deleteByIdOfAMissingRowReportsFalseWithoutDeleting() {
        when(repository.existsById(99L)).thenReturn(false);

        assertThat(service.deleteById(99L)).isFalse();
        verify(repository, never()).deleteById(99L);
    }
}