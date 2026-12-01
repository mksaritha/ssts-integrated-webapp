package org.sstamilschool.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.SuperAdminController;
import org.sstamilschool.model.SstsRole;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.service.FeatureFlagService;

import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * What the super-admin nav submenu and the /superadmin cards render when
 * modules are and are not released.
 *
 * <p>Complements {@code FeatureFlagAuthorizationManagerTest}, which pins the URL
 * decision with no Spring. This one pins the DISPLAY half: a module that is not
 * released must not be advertised in the nav, on the cards, or in the empty
 * state -- and a module that is released must appear in both places.
 */
@WebMvcTest(SuperAdminController.class)
@Import(TestSecurityConfig.class)
class FeatureFlagNavTest {

    @Autowired MockMvc mvc;

    @MockitoBean FeatureFlagService featureFlagService;

    private SstsUser superAdmin() {
        SstsUser user = new SstsUser();
        user.setId(1L);
        user.setUsername("boss");
        user.setFullName("Boss");
        SstsRole role = new SstsRole();
        role.setId(1L);
        role.setName("super_admin");
        user.setRole(role);
        return user;
    }

    @Test void unreleasedModulesAreAbsentFromTheNavAndTheCards() throws Exception {
        FeatureFlagTestSupport.noneReleased(featureFlagService);

        String dashboard = mvc.perform(get("/superadmin").with(user(superAdmin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // The empty state replaces the cards entirely -- and, crucially, carries
        // no /superadmin/<key> link of its own.
        org.assertj.core.api.Assertions.assertThat(dashboard).contains("No modules released yet");
        org.assertj.core.api.Assertions.assertThat(dashboard).doesNotContain("href=\"/superadmin/donors\"");
        org.assertj.core.api.Assertions.assertThat(dashboard).doesNotContain("href=\"/superadmin/users\"");

        // The nav is rendered on the same page, and it is gated the same way.
        org.assertj.core.api.Assertions.assertThat(dashboard).doesNotContain("href=\"/superadmin/calendar\"");
        org.assertj.core.api.Assertions.assertThat(dashboard).doesNotContain("href=\"/superadmin/reports\"");
        // ...but the module-space root stays reachable: it IS this page.
        org.assertj.core.api.Assertions.assertThat(dashboard).contains("href=\"/superadmin\"");
    }

    @Test void onlyReleasedModulesAppearInTheNavAndTheCards() throws Exception {
        FeatureFlagTestSupport.noneReleased(featureFlagService);
        org.mockito.Mockito.when(featureFlagService.releasedModuleKeys()).thenReturn(Set.of("donors"));
        org.mockito.Mockito.when(featureFlagService.isReleased("donors")).thenReturn(true);

        String html = mvc.perform(get("/superadmin").with(user(superAdmin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        org.assertj.core.api.Assertions.assertThat(html).contains("href=\"/superadmin/donors\"");
        // Both places, not just one: the nav submenu AND the dashboard card.
        org.assertj.core.api.Assertions.assertThat(html).contains("Manage Donors");
        // A released module means no empty state.
        org.assertj.core.api.Assertions.assertThat(html).doesNotContain("No modules released yet");
        // Everything still unreleased is gone from both.
        org.assertj.core.api.Assertions.assertThat(html).doesNotContain("href=\"/superadmin/calendar\"");
        org.assertj.core.api.Assertions.assertThat(html).doesNotContain("Manage Calendar");
    }

    @Test void allReleasedShowsEveryModuleAndNoEmptyState() throws Exception {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        mvc.perform(get("/superadmin").with(user(superAdmin())))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Manage Donors")))
                .andExpect(content().string(containsString("Manage Calendar")))
                .andExpect(content().string(containsString("View Reports")))
                .andExpect(content().string(not(containsString("No modules released yet"))));
    }
}