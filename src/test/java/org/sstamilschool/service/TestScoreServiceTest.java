package org.sstamilschool.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.model.SstsTestScore;
import org.sstamilschool.model.SstsTestType;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.repository.SstsTestScoreRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * TestScoreService against a mocked repository (no live DB, no Spring context --
 * the service is plain CRUD, so there is nothing to configure beyond the mock).
 *
 * <p>The case that matters is the null id: findById is called from a controller
 * that has already turned a missing row into a redirect, so a null slipping
 * through must produce an empty Optional rather than a repository call with a
 * null argument.
 */
class TestScoreServiceTest {

    private final SstsTestScoreRepository repository = mock(SstsTestScoreRepository.class);
    private final TestScoreService service = new TestScoreService(repository);

    private static SstsTestScore score(Long id, String earned, String max) {
        SstsStudent student = new SstsStudent();
        student.setId(4L);
        student.setFirstName("Kavya");
        student.setLastName("Raman");

        SstsTestType testType = new SstsTestType();
        testType.setId(2L);
        testType.setName("Unit 2");

        SstsUser recorder = new SstsUser();
        recorder.setId(1L);

        SstsTestScore s = new SstsTestScore();
        s.setId(id);
        s.setStudent(student);
        s.setTestType(testType);
        s.setTestDate(LocalDate.parse("2026-02-13"));
        s.setScore(new BigDecimal(earned));
        s.setMaxScore(new BigDecimal(max));
        s.setRecordedBy(recorder);
        return s;
    }

    // -------------------------------------------------------------- findAll

    @Test
    void findAllReturnsEveryRow() {
        when(repository.findAll()).thenReturn(List.of(
                score(1L, "45.00", "50.00"),
                score(2L, "88.50", "100.00")));

        List<SstsTestScore> found = service.findAll();

        assertThat(found).hasSize(2);
        assertThat(found.get(0).getScore()).isEqualByComparingTo(new BigDecimal("45.00"));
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
        when(repository.findById(1L)).thenReturn(Optional.of(score(1L, "45.00", "50.00")));

        Optional<SstsTestScore> found = service.findById(1L);

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(1L);
        assertThat(found.get().getTestType().getName()).isEqualTo("Unit 2");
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
        SstsTestScore s = score(null, "91.25", "100.00");
        when(repository.save(s)).thenAnswer(i -> i.getArgument(0));

        SstsTestScore saved = service.save(s);

        assertThat(saved.getScore()).isEqualByComparingTo(new BigDecimal("91.25"));
        assertThat(saved.getMaxScore()).isEqualByComparingTo(new BigDecimal("100.00"));
        verify(repository).save(s);
    }

    /** The entity's own default, which the form leaves to when the box is blank. */
    @Test
    void maxScoreDefaultsToOneHundred() {
        assertThat(new SstsTestScore().getMaxScore()).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    /**
     * BigDecimal, never double: two decimals must survive the round trip exactly.
     * A float would turn 88.50 into 88.5 and can drift on longer fractions.
     */
    @Test
    void theScoreKeepsItsExactDecimalValue() {
        SstsTestScore saved = score(null, "88.50", "100.00");

        assertThat(saved.getScore().scale()).isEqualTo(2);
        assertThat(saved.getScore()).isEqualByComparingTo(new BigDecimal("88.50"));
    }

    // ------------------------------------------------------------ deleteById

    @Test
    void deleteByIdRemovesTheRow() {
        service.deleteById(1L);

        verify(repository).deleteById(1L);
    }
}