package org.sstamilschool.service;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.sstamilschool.model.SstsFeatureFlag;
import org.sstamilschool.repository.SstsFeatureFlagRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * FeatureFlagService against a mocked repository (no live DB).
 *
 * <p>The service is three methods, so the tests are about the two answers that
 * matter: an UNKNOWN module is not released (the fail-closed default), and a
 * null key is not released either rather than throwing on the way to the
 * repository.
 */
class FeatureFlagServiceTest {

    private final SstsFeatureFlagRepository repository = mock(SstsFeatureFlagRepository.class);
    private final FeatureFlagService service = new FeatureFlagService(repository);

    private static SstsFeatureFlag flag(String key) {
        SstsFeatureFlag f = new SstsFeatureFlag();
        f.setModuleKey(key);
        return f;
    }

    @Test void aReleasedModuleIsReleased() {
        when(repository.countReleased("donors")).thenReturn(1L);
        assertThat(service.isReleased("donors")).isTrue();
        verify(repository).countReleased("donors");
    }

    @Test void anUnreleasedModuleIsNotReleased() {
        when(repository.countReleased("donors")).thenReturn(0L);
        assertThat(service.isReleased("donors")).isFalse();
    }

    /**
     * Fails CLOSED. A module with no flag row (someone deleted it, or forgot the
     * seed) must read as unreleased, so the URL gate hides it rather than
     * exposing a screen whose release state nobody knows.
     */
    @Test void aModuleWithNoFlagRowIsNotReleased() {
        when(repository.countReleased("ghost")).thenReturn(0L);
        assertThat(service.isReleased("ghost")).isFalse();
    }

    /** A null key must not reach the repository at all. */
    @Test void aNullKeyIsNotReleasedAndIsNeverLookedUp() {
        assertThat(service.isReleased(null)).isFalse();
        verify(repository, org.mockito.Mockito.never()).countReleased(org.mockito.ArgumentMatchers.anyString());
    }

    @Test void releasedModuleKeysIsTheReleasedSet() {
        when(repository.findAllReleased()).thenReturn(List.of(flag("calendar"), flag("donors")));
        assertThat(service.releasedModuleKeys()).containsExactlyInAnyOrder("calendar", "donors");
    }

    @Test void anEmptyDatabaseYieldsNoReleasedModules() {
        when(repository.findAllReleased()).thenReturn(List.of());
        assertThat(service.releasedModuleKeys()).isEmpty();
    }

    @Test void findAllIsOrderedForTheAdminListing() {
        when(repository.findAllByOrderByIdAsc()).thenReturn(List.of(flag("calendar"), flag("donors")));
        assertThat(service.findAll()).extracting(SstsFeatureFlag::getModuleKey)
                .containsExactly("calendar", "donors");
    }
}