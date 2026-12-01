package org.sstamilschool.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.model.SstsSchedule;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.repository.SstsScheduleRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ScheduleService against a mocked repository (no live DB, no Spring context --
 * the service is plain CRUD, so there is nothing to configure beyond the mock).
 *
 * <p>The case that matters is the null id: findById is called from a controller
 * that has already turned a missing row into a redirect, so a null slipping
 * through must produce an empty Optional rather than a repository call with a
 * null argument.
 */
class ScheduleServiceTest {

    private final SstsScheduleRepository repository = mock(SstsScheduleRepository.class);
    private final ScheduleService service = new ScheduleService(repository);

    private static SstsStudent student(long id, String first, String last) {
        SstsStudent s = new SstsStudent();
        s.setId(id);
        s.setFirstName(first);
        s.setLastName(last);
        s.setEnrollmentDate(LocalDate.parse("2026-08-15"));
        return s;
    }

    private static SstsSection section(long id, String room) {
        SstsCourse course = new SstsCourse();
        course.setId(2L);
        course.setCode("TAM101");
        course.setName("Tamil I");
        SstsSection sec = new SstsSection();
        sec.setId(id);
        sec.setCourse(course);
        sec.setRoom(room);
        sec.setPeriod(3);
        sec.setCapacity(20);
        return sec;
    }

    private static SstsSchedule schedule(long id, String studentFirst, String studentLast, String room, String term) {
        SstsSchedule s = new SstsSchedule();
        s.setId(id);
        s.setStudent(student(4L, studentFirst, studentLast));
        s.setSection(section(9L, room));
        s.setAcademicYear("2026-2027");
        s.setTerm(term);
        return s;
    }

    // -------------------------------------------------------------- findAll

    @Test
    void findAllReturnsEveryRow() {
        when(repository.findAll()).thenReturn(List.of(
                schedule(1L, "Kavya", "Raman", "B-12", "Fall"),
                schedule(2L, "Arun", "Sundaram", "B-14", "Spring")));

        List<SstsSchedule> found = service.findAll();

        assertThat(found).hasSize(2);
        assertThat(found.get(0).getStudent().getLastName()).isEqualTo("Raman");
        assertThat(found.get(1).getTerm()).isEqualTo("Spring");
        verify(repository).findAll();
    }

    @Test
    void findAllOnAnEmptyTableIsAnEmptyListNotNull() {
        when(repository.findAll()).thenReturn(List.of());

        assertThat(service.findAll()).isEmpty();
    }

    // ------------------------------------------------------------- findById

    @Test
    void findByIdReturnsTheRow() {
        when(repository.findById(1L)).thenReturn(Optional.of(schedule(1L, "Kavya", "Raman", "B-12", "Fall")));

        Optional<SstsSchedule> found = service.findById(1L);

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(1L);
        assertThat(found.get().getSection().getCourse().getName()).isEqualTo("Tamil I");
    }

    @Test
    void findByIdOnAMissingRowIsEmpty() {
        when(repository.findById(404L)).thenReturn(Optional.empty());

        assertThat(service.findById(404L)).isEmpty();
    }

    /**
     * A null id must short-circuit here rather than reach the repository, where it
     * would be an argument the persistence layer cannot act on.
     */
    @Test
    void findByIdOfNullIsEmptyAndNeverReachesTheRepository() {
        assertThat(service.findById(null)).isEmpty();

        verify(repository, never()).findById(null);
    }

    // ----------------------------------------------------------------- save

    @Test
    void saveReturnsTheSavedRow() {
        SstsSchedule s = schedule(0L, "Meera", "Iyer", "B-16", "Fall");
        when(repository.save(s)).thenAnswer(i -> i.getArgument(0));

        SstsSchedule saved = service.save(s);

        assertThat(saved.getAcademicYear()).isEqualTo("2026-2027");
        assertThat(saved.getTerm()).isEqualTo("Fall");
        assertThat(saved.getStudent().getFirstName()).isEqualTo("Meera");
        verify(repository).save(s);
    }

    /**
     * Master data defaults to active, so a schedule that never had the checkbox
     * ticked is an ACTIVE enrolment rather than a withdrawn one.
     */
    @Test
    void aNewScheduleIsActiveByDefault() {
        assertThat(new SstsSchedule().isIsActive()).isTrue();
    }

    // ------------------------------------------------------------ deleteById

    @Test
    void deleteByIdRemovesTheRow() {
        service.deleteById(1L);

        verify(repository).deleteById(1L);
    }
}