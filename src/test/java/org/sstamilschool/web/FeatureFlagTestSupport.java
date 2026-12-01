package org.sstamilschool.web;

import java.util.Set;

import org.mockito.Mockito;

import org.sstamilschool.service.FeatureFlagService;

/**
 * Shared feature-flag stubbing for the @WebMvcTest slices.
 *
 * <p>CommonModelAdvice is a @ControllerAdvice and so IS loaded by every slice,
 * which means every slice now needs a {@code FeatureFlagService} bean. Defaulting
 * it to "everything released" keeps each slice's existing assertions meaning what
 * they meant before flags existed -- a nav test asserting
 * {@code href="/superadmin/team"} is present should keep passing, because the
 * question it asks is "does a super-admin see the team link?", not "is team on?".
 *
 * <p>The gate's OWN behaviour is not tested through this helper. It is pinned in
 * {@code FeatureFlagAuthorizationManagerTest} (the URL decision, no Spring) and
 * in {@code FeatureFlagNavTest} (which modules the nav and the dashboard cards
 * render), both of which stub the opposite way on purpose.
 */
final class FeatureFlagTestSupport {

    /** The seeded module keys the nav and the cards know about, as token {@code @MockitoBean} types need. */
    static final Set<String> ALL_MODULE_KEYS = Set.of(
            "announcements", "calendar", "gallery", "team", "users",
            "roles", "donors", "donations", "reports", "locations",
            "doctors", "enrollment-reasons", "truancy-rules",
            "attendance-reasons", "attendance-statuses", "attendance",
            "enrollment", "courses", "sections", "gradebook",
            "grading-scales", "schedules", "transcripts", "test-scores",
            "classrooms", "attendance-sessions", "attendance-entries",
            "enrollment-history", "test-types", "assignment-categories",
            "assignments", "assignment-grades", "honor-roll-rules");

    private FeatureFlagTestSupport() {
    }

    /** Every module reads as released: the pre-feature-flag behaviour. */
    static FeatureFlagService allReleased(FeatureFlagService service) {
        Mockito.when(service.releasedModuleKeys()).thenReturn(ALL_MODULE_KEYS);
        Mockito.when(service.isReleased(Mockito.anyString())).thenReturn(true);
        return service;
    }

    /** No module is released: the state of a freshly-seeded database. */
    static FeatureFlagService noneReleased(FeatureFlagService service) {
        Mockito.when(service.releasedModuleKeys()).thenReturn(Set.of());
        Mockito.when(service.isReleased(Mockito.anyString())).thenReturn(false);
        return service;
    }
}