package org.sstamilschool.config;

import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import org.sstamilschool.service.FeatureFlagService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The /superadmin/** release gate, without a Spring context.
 *
 * <p>This is the class that decides whether a module URL resolves, and it lives
 * in the security chain precisely BECAUSE it is invisible to the @WebMvcTest
 * slice -- which is also why it needs a direct test. A slice could not catch a
 * regression here: TestSecurityConfig permits every URL.
 */
class FeatureFlagAuthorizationManagerTest {

    private final FeatureFlagService flags = mock(FeatureFlagService.class);
    private final FeatureFlagAuthorizationManager gate = new FeatureFlagAuthorizationManager(flags);

    private static final Authentication SUPER_ADMIN = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
            "principal", "n/a", AuthorityUtils.createAuthorityList("ROLE_SUPER_ADMIN"));

    private boolean decide(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        return gate.check(() -> SUPER_ADMIN, new RequestAuthorizationContext(request)).isGranted();
    }

    @Test void aReleasedModuleResolves() {
        when(flags.isReleased("donors")).thenReturn(true);
        assertThat(decide("/superadmin/donors")).isTrue();
    }

    @Test void anUnreleasedModuleIsRefused() {
        when(flags.isReleased("donors")).thenReturn(false);
        assertThat(decide("/superadmin/donors")).isFalse();
    }

    /**
     * The sub-paths belong to their module, not to themselves. A CRUD screen has
     * list, form and delete URLs, and gating only the list would leave the rest
     * reachable.
     */
    @Test void everySubPathOfAModuleGatesOnThatModule() {
        when(flags.isReleased("users")).thenReturn(true);
        assertThat(decide("/superadmin/users")).isTrue();
        assertThat(decide("/superadmin/users/new")).isTrue();
        assertThat(decide("/superadmin/users/5")).isTrue();
        assertThat(decide("/superadmin/users/5/edit")).isTrue();
        verify(flags, org.mockito.Mockito.times(4)).isReleased("users");
    }

    @Test void anUnreleasedModuleRefusesAllOfItsSubPaths() {
        when(flags.isReleased("users")).thenReturn(false);
        assertThat(decide("/superadmin/users/5/edit")).isFalse();
    }

    /**
     * The module-space ROOT is not a module. It is always reachable, because it
     * is also where the "nothing released yet" empty state lives.
     */
    @Test void theModuleSpaceRootIsNotGated() {
        assertThat(decide("/superadmin")).isTrue();
        verify(flags, never()).isReleased(anyString());
    }

    /**
     * A path that is not a well-formed module key is GRANTED, so the normal
     * dispatcher produces an honest 404. Denying it would turn a typo into a
     * misleading "not released", and the shape test is the same one the DB CHECK
     * on module_key enforces.
     */
    @Test void anUnshapedPathIsLeftToTheDispatcher() {
        assertThat(decide("/superadmin/DONORS")).isTrue();
        assertThat(decide("/superadmin/donors.list")).isTrue();
        assertThat(decide("/superadmin/")).isTrue();
        assertThat(decide("/superadmin/9donors")).isTrue();
        assertThat(decide("/superadmin/do nors")).isTrue();
        assertThat(decide("/superadmin/")).isTrue();
        verify(flags, never()).isReleased(anyString());
    }

    @Test void aHyphenatedModuleKeyIsAccepted() {
        when(flags.isReleased("attendance-reasons")).thenReturn(true);
        assertThat(decide("/superadmin/attendance-reasons")).isTrue();
        assertThat(decide("/superadmin/attendance-reasons/new")).isTrue();
        verify(flags, org.mockito.Mockito.times(2)).isReleased("attendance-reasons");
    }

    @Test void aHyphenatedUnreleasedModuleIsRefused() {
        when(flags.isReleased("test-scores")).thenReturn(false);
        assertThat(decide("/superadmin/test-scores")).isFalse();
    }

    @Test void aContextPathIsStrippedBeforeTheModuleIsRead() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app/superadmin/donors");
        request.setContextPath("/app");
        when(flags.isReleased("donors")).thenReturn(true);
        assertThat(gate.check(() -> SUPER_ADMIN, new RequestAuthorizationContext(request)).isGranted()).isTrue();
        verify(flags).isReleased("donors");
    }

    @Test void moduleKeyOfReadsTheFirstSegmentOnly() {
        assertThat(FeatureFlagAuthorizationManager.moduleKeyOf(request("/superadmin/donations")))
                .isEqualTo("donations");
        assertThat(FeatureFlagAuthorizationManager.moduleKeyOf(request("/superadmin/donations/7")))
                .isEqualTo("donations");
        assertThat(FeatureFlagAuthorizationManager.moduleKeyOf(request("/superadmin"))).isNull();
        assertThat(FeatureFlagAuthorizationManager.moduleKeyOf(request("/dashboard"))).isNull();
    }

    private static MockHttpServletRequest request(String path) {
        return new MockHttpServletRequest("GET", path);
    }

    /** Unused today, but keeps the anonymous case explicit: this gate does not authenticate. */
    @SuppressWarnings("unused")
    private static final Supplier<Authentication> ANONYMOUS =
            () -> new AnonymousAuthenticationToken("key", "anonymous", java.util.List.of());
}