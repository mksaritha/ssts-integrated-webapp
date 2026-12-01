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

import org.sstamilschool.model.SstsGradingScale;
import org.sstamilschool.repository.SstsGradingScaleRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for GradingScaleService against a mocked
 * SstsGradingScaleRepository (no live DB).
 */
@SpringJUnitConfig(classes = { GradingScaleServiceTest.TestConfig.class })
class GradingScaleServiceTest {

    @Autowired GradingScaleService gradingScaleService;
    @Autowired SstsGradingScaleRepository gradingScaleRepository;

    @Configuration
    static class TestConfig {
        @Bean
        SstsGradingScaleRepository gradingScaleRepository() {
            return mock(SstsGradingScaleRepository.class);
        }

        @Bean
        GradingScaleService gradingScaleService(SstsGradingScaleRepository repository) {
            return new GradingScaleService(repository);
        }
    }

    @BeforeEach
    void setup() {
        clearInvocations(gradingScaleRepository);
    }

    @Test void findAllDelegatesToRepository() {
        List<SstsGradingScale> scales = List.of(scale("Standard"), scale("Honors"));
        when(gradingScaleRepository.findAll()).thenReturn(scales);
        assertThat(gradingScaleService.findAll()).containsExactlyElementsOf(scales);
        verify(gradingScaleRepository).findAll();
    }

    @Test void findByIdDelegatesToRepository() {
        SstsGradingScale scale = scale("Standard");
        scale.setId(1L);
        when(gradingScaleRepository.findById(1L)).thenReturn(Optional.of(scale));
        assertThat(gradingScaleService.findById(1L)).contains(scale);
        verify(gradingScaleRepository).findById(1L);
    }

    @Test void findByIdWithNullReturnsEmpty() {
        assertThat(gradingScaleService.findById(null)).isEmpty();
    }

    @Test void saveDelegatesToRepository() {
        SstsGradingScale scale = new SstsGradingScale();
        when(gradingScaleRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        SstsGradingScale saved = gradingScaleService.save(scale);
        assertThat(saved).isSameAs(scale);
        verify(gradingScaleRepository).save(scale);
    }

    @Test void deleteByIdDelegatesToRepository() {
        gradingScaleService.deleteById(1L);
        verify(gradingScaleRepository).deleteById(1L);
    }

    private static SstsGradingScale scale(String name) {
        SstsGradingScale s = new SstsGradingScale();
        s.setName(name);
        s.setMinA(new BigDecimal("90.00"));
        s.setMinB(new BigDecimal("80.00"));
        s.setMinC(new BigDecimal("70.00"));
        s.setMinD(new BigDecimal("60.00"));
        s.setIsWeighted(false);
        s.setIsDefault(true);
        s.setIsActive(true);
        return s;
    }
}
