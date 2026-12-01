package org.sstamilschool.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.model.SstsHonorRollRule;
import org.sstamilschool.repository.SstsHonorRollRuleRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for HonorRollRuleService against a mocked
 * SstsHonorRollRuleRepository (no live DB), mirroring the other admin service
 * tests (e.g. RoleAdminServiceTest).
 *
 * <p>clearInvocations in @BeforeEach matters here: the mock repository is a
 * singleton bean in a cached context, so invocation counts leak between methods.
 */
@SpringJUnitConfig(classes = { HonorRollRuleServiceTest.TestConfig.class })
class HonorRollRuleServiceTest {

    @Autowired HonorRollRuleService honorRollRuleService;
    @Autowired SstsHonorRollRuleRepository honorRollRuleRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsHonorRollRuleRepository honorRollRuleRepository() {
            return mock(SstsHonorRollRuleRepository.class);
        }

        @Bean
        HonorRollRuleService honorRollRuleService(SstsHonorRollRuleRepository repository) {
            return new HonorRollRuleService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(honorRollRuleRepository);
    }

    @Test void findAllDelegatesToRepository() {
        List<SstsHonorRollRule> rules = List.of(rule("Gold Honor Roll", "3.50"),
                rule("Silver Honor Roll", "3.00"));
        when(honorRollRuleRepository.findAll()).thenReturn(rules);

        assertThat(honorRollRuleService.findAll()).containsExactlyElementsOf(rules);
        verify(honorRollRuleRepository).findAll();
    }

    @Test void findAllReturnsEmptyListWhenThereAreNoRules() {
        when(honorRollRuleRepository.findAll()).thenReturn(List.of());
        assertThat(honorRollRuleService.findAll()).isEmpty();
    }

    @Test void findByIdDelegatesToRepository() {
        SstsHonorRollRule stored = rule("Gold Honor Roll", "3.50");
        stored.setId(1L);
        when(honorRollRuleRepository.findById(1L)).thenReturn(Optional.of(stored));

        Optional<SstsHonorRollRule> found = honorRollRuleService.findById(1L);

        assertThat(found).contains(stored);
        verify(honorRollRuleRepository).findById(1L);
    }

    @Test void findByIdReturnsEmptyForAMissingId() {
        when(honorRollRuleRepository.findById(99L)).thenReturn(Optional.empty());
        assertThat(honorRollRuleService.findById(99L)).isEmpty();
    }

    @Test void findByIdReturnsEmptyForANullIdAndNeverHitsTheRepository() {
        assertThat(honorRollRuleService.findById(null)).isEmpty();
        // The null guard short-circuits before the repository, so a null id can
        // never become a findById(null) that throws at the proxy.
        verify(honorRollRuleRepository, never()).findById(org.mockito.ArgumentMatchers.any());
    }

    @Test void saveReturnsThePersistedEntity() {
        SstsHonorRollRule toSave = rule("Gold Honor Roll", "3.50");
        when(honorRollRuleRepository.save(toSave)).thenReturn(toSave);

        assertThat(honorRollRuleService.save(toSave)).isSameAs(toSave);
        verify(honorRollRuleRepository).save(toSave);
    }

    @Test void saveKeepsEveryThresholdItWasGiven() {
        SstsHonorRollRule toSave = rule("Weighted Gold", "4.25");
        toSave.setMinGradePercentage(new BigDecimal("92.50"));
        toSave.setIsWeighted(true);
        toSave.setIsActive(false);
        when(honorRollRuleRepository.save(toSave)).thenReturn(toSave);

        SstsHonorRollRule saved = honorRollRuleService.save(toSave);

        assertThat(saved.getName()).isEqualTo("Weighted Gold");
        assertThat(saved.getMinGpa()).isEqualByComparingTo("4.25");
        assertThat(saved.getMinGradePercentage()).isEqualByComparingTo("92.50");
        assertThat(saved.isIsWeighted()).isTrue();
        assertThat(saved.isIsActive()).isFalse();
    }

    @Test void deleteByIdDelegatesToRepository() {
        honorRollRuleService.deleteById(1L);
        verify(honorRollRuleRepository).deleteById(1L);
    }

    private static SstsHonorRollRule rule(String name, String minGpa) {
        SstsHonorRollRule r = new SstsHonorRollRule();
        r.setName(name);
        r.setMinGpa(new BigDecimal(minGpa));
        r.setIsActive(true);
        return r;
    }
}
