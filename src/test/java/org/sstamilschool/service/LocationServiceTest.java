package org.sstamilschool.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import org.sstamilschool.config.CacheConfig;
import org.sstamilschool.model.SstsLocation;
import org.sstamilschool.repository.SstsLocationRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * LocationService is a thin pass-through to the repository, so these tests pin
 * that delegation rather than any business rule: the read uses findAll, an
 * unknown or null id is an empty Optional rather than an exception, and both
 * writes reach the repository.
 *
 * <p>Mocked-bean tests share one context across methods, so invocation counts
 * are cleared before each test rather than asserted against a running total.
 */
@SpringJUnitConfig(classes = { CacheConfig.class, LocationServiceTest.TestConfig.class })
class LocationServiceTest {

    @Autowired LocationService locationService;
    @Autowired SstsLocationRepository locationRepo;

    @Configuration
    static class TestConfig {
        @Bean
        SstsLocationRepository locationRepository() {
            return mock(SstsLocationRepository.class);
        }

        @Bean
        LocationService locationService(SstsLocationRepository locationRepository) {
            return new LocationService(locationRepository);
        }
    }

    private static SstsLocation location(long id, String name) {
        SstsLocation location = new SstsLocation();
        location.setId(id);
        location.setName(name);
        return location;
    }

    @BeforeEach
    void reset() {
        clearInvocations(locationRepo);
    }

    // ------------------------------------------------------------------ read

    @Test
    void findAllReturnsEveryLocation() {
        List<SstsLocation> locations = List.of(
                location(1L, "Dunwoody Campus"),
                location(2L, "Marietta Annex"));
        when(locationRepo.findAll()).thenReturn(locations);

        assertThat(locationService.findAll()).containsExactlyElementsOf(locations);
    }

    @Test
    void findAllReturnsAnEmptyListRatherThanNull() {
        when(locationRepo.findAll()).thenReturn(List.of());

        assertThat(locationService.findAll()).isEmpty();
    }

    @Test
    void findByIdReturnsTheStoredLocation() {
        when(locationRepo.findById(1L)).thenReturn(Optional.of(location(1L, "Dunwoody Campus")));

        assertThat(locationService.findById(1L)).map(SstsLocation::getName).contains("Dunwoody Campus");
    }

    @Test
    void findByIdReturnsEmptyForAnUnknownId() {
        when(locationRepo.findById(404L)).thenReturn(Optional.empty());

        assertThat(locationService.findById(404L)).isEmpty();
    }

    @Test
    void findByIdShortCircuitsOnANullIdWithoutTouchingTheRepository() {
        assertThat(locationService.findById(null)).isEmpty();

        verify(locationRepo, org.mockito.Mockito.never()).findById(null);
    }

    // ----------------------------------------------------------------- write

    @Test
    void saveReturnsWhatTheRepositoryStored() {
        SstsLocation location = location(0L, "Roswell Campus");
        location.setStartDate(LocalDate.parse("2026-08-01"));
        when(locationRepo.save(location)).thenReturn(location);

        assertThat(locationService.save(location)).isSameAs(location);
        verify(locationRepo).save(location);
    }

    @Test
    void deleteByIdRemovesTheRow() {
        locationService.deleteById(3L);

        verify(locationRepo).deleteById(3L);
    }

    @Test
    void aNewLocationDefaultsToActive() {
        // The form's checkbox is the only writer of isActive, and an unticked box
        // is absent from the POST, so the field initializer is what makes a new
        // row visible by default.
        assertThat(new SstsLocation().isIsActive()).isTrue();
    }
}