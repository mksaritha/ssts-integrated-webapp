package org.sstamilschool.web;


import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.junit.jupiter.api.BeforeEach;
import org.sstamilschool.controller.DashboardController;
import org.sstamilschool.controller.SuperAdminController;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.model.SstsRole;
import org.sstamilschool.repository.SstsUserRepository;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import org.sstamilschool.service.FeatureFlagService;

/**
 * Guards the discoverability of the /superadmin/** modules.
 *
 * <p>After login every admin lands on /dashboard (LoginService redirects by
 * userType), so this template is the ONLY place the super-admin modules can be
 * reached from. isSuperAdmin must be driven by the ROLE, never by userType --
 * a plain 'admin' would otherwise see links that 403.
 */
@WebMvcTest({DashboardController.class, SuperAdminController.class})
@Import(TestSecurityConfig.class)
class DashboardControllerTest {

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    // The controller re-reads the signed-in user's row instead of rendering the
    // login-time principal, so every test has to say what the row holds.
    @MockitoBean SstsUserRepository userRepository;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(String roleName) {
        SstsRole role = new SstsRole();
        role.setName(roleName);
        SstsUser user = new SstsUser();
        user.setId(1L);
        user.setFullName("Test User");
        user.setUserType("admin");
        user.setRole(role);
        authenticate(user);
    }

    private void authenticate(SstsUser user) {
        // Default: the stored row and the principal agree, which is the normal case
        // straight after login. Tests that care about them disagreeing override this.
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(user));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        user, "n/a", user.getAuthorities()));
        SecurityContextHolder.setContext(context);
    }

    @Test void superAdminSeesTheSuperAdminModules() throws Exception {
        authenticate("super_admin");

        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andExpect(model().attribute("isSuperAdmin", true))
                // The admin dashboard no longer contains the super-admin module cards.
                // Those cards moved to /superadmin. This test now asserts they are ABSENT
                // from the admin dashboard, while the shared nav still provides the links.
                .andExpect(content().string(not(containsString("Super-admin modules"))))
                .andExpect(content().string(not(containsString("Manage Announcements"))))
                .andExpect(content().string(not(containsString("Manage Calendar"))))
                .andExpect(content().string(not(containsString("Manage Team"))))
                .andExpect(content().string(not(containsString("Manage Gallery"))));
    }

    @Test void plainAdminDoesNotSeeSuperAdminLinks() throws Exception {
        // user_type is still 'admin' -- only the role differs. Authorization must
        // come from the role, so these links must stay hidden.
        authenticate("admin");

        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andExpect(model().attribute("isSuperAdmin", false))
                .andExpect(content().string(not(containsString("href=\"/superadmin"))));
    }

    @Test void staffRoutesToAdminDashboardWithoutSuperAdminLinks() throws Exception {
        SstsRole role = new SstsRole();
        role.setName("teacher");
        SstsUser user = new SstsUser();
        user.setId(2L);
        user.setFullName("Staff User");
        user.setUserType("staff");
        user.setRole(role);
        authenticate(user);

        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/dashboard"))
                .andExpect(model().attribute("isSuperAdmin", false))
                .andExpect(content().string(not(containsString("href=\"/superadmin"))));
    }

    @Test void parentUserSeesParentDashboardWithPageHeading() throws Exception {
        SstsRole role = new SstsRole();
        role.setName("volunteer_coordinator");
        SstsUser user = new SstsUser();
        user.setId(3L);
        user.setFullName("Parent User");
        user.setUserType("parent");
        user.setRole(role);
        authenticate(user);

        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/dashboard"))
                .andExpect(model().attribute("isSuperAdmin", false))
                .andExpect(content().string(containsString("class=\"page-heading\"")))
                .andExpect(content().string(containsString("PARENT PORTAL")))
                .andExpect(content().string(containsString("Welcome, Parent User")))
                .andExpect(content().string(not(containsString("template-hero"))));
    }

    /**
     * The parent dashboard must not link to a page that does not exist.
     *
     * <p>It used to: the cards linked to /announcements and /volunteer, and NO
     * controller maps either path. They fell through to anyRequest().authenticated(),
     * so a logged-in parent -- the only person who ever sees this page -- got a
     * bare 404 from a button on their own dashboard.
     *
     * <p>Asserted as an absence over the rendered hrefs, because a 404 is
     * invisible to a status-code-only test on a page that otherwise renders fine.
     * Both paths are listed explicitly rather than checked against a route table,
     * so adding a new dead link later still has to be added here deliberately.
     */
    /**
     * The dashboard must render the ROW, not the login-time principal. The principal
     * here still carries the default answer while the stored row says the opposite --
     * exactly the state a parent is in after saving /parent/volunteering and coming
     * back through the nav. Rendering the principal would make the dashboard tell a
     * parent who just opted IN that they have not, on the page that advertises the
     * whole feature.
     */
    @Test void theParentDashboardShowsTheCurrentVolunteeringAnswer() throws Exception {
        SstsUser principal = new SstsUser();
        principal.setId(4L);
        principal.setFullName("Parent User");
        principal.setUserType("parent");
        principal.setWantsToVolunteer(false); // the stale login-time snapshot
        authenticate(principal);

        SstsUser stored = new SstsUser();
        stored.setId(4L);
        stored.setFullName("Parent User");
        stored.setUserType("parent");
        stored.setWantsToVolunteer(true);
        stored.setVolunteerAreas("teaching_tamil, kitchen");
        when(userRepository.findById(4L)).thenReturn(Optional.of(stored));

        mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andExpect(view().name("parent/dashboard"))
                .andExpect(content().string(containsString("listed as willing to volunteer")))
                .andExpect(content().string(containsString("teaching_tamil, kitchen")));
    }

    @Test void theParentDashboardLinksToNoDeadPages() throws Exception {
        SstsRole role = new SstsRole();
        role.setName("volunteer_coordinator");
        SstsUser user = new SstsUser();
        user.setId(3L);
        user.setFullName("Parent User");
        user.setUserType("parent");
        user.setRole(role);
        authenticate(user);

        String html = mvc.perform(get("/dashboard"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html)
                .doesNotContain("href=\"/volunteer\"")
                .doesNotContain("href=\"/announcements\"")
                // the cards that replaced them point somewhere real
                .contains("href=\"/contact\"")
                .contains("href=\"/calendar\"");
    }

    @Test void superAdminLandingPageRendersModuleCards() throws Exception {
        authenticate("super_admin");

        mvc.perform(get("/superadmin"))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/dashboard"))
                .andExpect(model().attribute("isSuperAdmin", true))
                // The four module cards with their distinctive headings
                .andExpect(content().string(containsString("Announcements")))
                .andExpect(content().string(containsString("Calendar Events")))
                .andExpect(content().string(containsString("Team Members")))
                .andExpect(content().string(containsString("Gallery")))
                // The four module action links
                .andExpect(content().string(containsString("/superadmin/announcements")))
                .andExpect(content().string(containsString("/superadmin/calendar")))
                .andExpect(content().string(containsString("/superadmin/team")))
                .andExpect(content().string(containsString("/superadmin/gallery")))
                // Card button labels
                .andExpect(content().string(containsString("Manage Announcements")))
                .andExpect(content().string(containsString("Manage Calendar")))
                .andExpect(content().string(containsString("Manage Team")))
                .andExpect(content().string(containsString("Manage Gallery")));
    }
}
