package org.sstamilschool.service;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.sstamilschool.model.SstsTruancyRule;
import org.sstamilschool.repository.SstsTruancyRuleRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Plain Mockito test for TruancyRuleService -- no Spring context, because the
 * service is uncached and touches no collaborators beyond its repository.
 *
 * <p>deleteById is the case worth pinning: it check-then-acts on
 * existsById and reports a missing row by returning false WITHOUT calling
 * deleteById on the repository, so a delete request for a row that is not
 * there is a no-op rather than a second delete. Anything else here is a thin
 * pass-through, asserted so the delegation cannot silently change shape.
 */
@ExtendWith(MockitoExtension.class)
class TruancyRuleServiceTest {

    @Mock SstsTruancyRuleRepository repository;

    @InjectMocks TruancyRuleService service;

    private SstsTruancyRule rule(Long id) {
        SstsTruancyRule rule = new SstsTruancyRule();
        rule.setId(id);
        rule.setMinAge(6);
        rule.setMaxAge(16);
        rule.setThresholdDays(10);
        rule.setThresholdPeriodDays(30);
        rule.setNotificationEnabled(true);
        rule.setIsActive(true);
        return rule;
    }

    @Test void findAllReturnsEveryRule() {
        List<SstsTruancyRule> rules = List.of(rule(1L), rule(2L));
        when(repository.findAll()).thenReturn(rules);

        assertThat(service.findAll()).containsExactlyElementsOf(rules);
        verify(repository).findAll();
    }

    @Test void findByIdReturnsTheRule() {
        SstsTruancyRule stored = rule(1L);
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
        SstsTruancyRule rule = rule(1L);
        when(repository.save(rule)).thenReturn(rule);

        assertThat(service.save(rule)).isSameAs(rule);
        verify(repository).save(rule);
    }

    @Test void deleteByIdRemovesAnExistingRule() {
        when(repository.existsById(1L)).thenReturn(true);

        assertThat(service.deleteById(1L)).isTrue();
        verify(repository).deleteById(1L);
    }

    @Test void deleteByIdReportsFalseAndDeletesNothingWhenAbsent() {
        when(repository.existsById(99L)).thenReturn(false);

        assertThat(service.deleteById(99L)).isFalse();
        verify(repository, never()).deleteById(99L);
    }
}