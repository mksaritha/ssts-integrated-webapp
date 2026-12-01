package org.sstamilschool.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.HonorRollRuleAdminController;
import org.sstamilschool.model.SstsHonorRollRule;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.HonorRollRuleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Mirrors RoleAdminControllerTest / TruancyRuleAdminControllerTest for the
 * /superadmin/honor-roll-rules module. TestSecurityConfig permitAll's every
 * URL, so the real SecurityConfig filter chain is not exercised here --
 * @PreAuthorize on the controller still denies anonymous and non-super-admin
 * users (the saved-request redirect lives in the real filter chain, verified
 * elsewhere).
 */
@WebMvcTest(HonorRollRuleAdminController.class)
@Import(TestSecurityConfig.class)
class HonorRollRuleAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean HonorRollRuleService honorRollRuleService;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        SstsHonorRollRule rule = new SstsHonorRollRule();
        rule.setId(1L);
        rule.setName("Gold Honor Roll");
        rule.setMinGpa(new BigDecimal("3.50"));
        rule.setMinGradePercentage(new BigDecimal("90.00"));
        rule.setIsWeighted(false);
        rule.setIsActive(true);

        Mockito.when(honorRollRuleService.findAll()).thenReturn(List.of(rule));
        Mockito.when(honorRollRuleService.findById(1L)).thenReturn(Optional.of(rule));
        Mockito.when(honorRollRuleService.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/honor-roll-rules"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/honor-roll-rules").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/honor-roll-rules").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/honor-roll-rules/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove the thresholds (and the shared delete-confirm
                // script) actually reached the response, not just that the view
                // name resolved.
                .andExpect(content().string(containsString("Gold Honor Roll")))
                .andExpect(content().string(containsString("3.50")))
                .andExpect(content().string(containsString("90.00")))
                .andExpect(content().string(containsString("Unweighted")))
                .andExpect(content().string(containsString("Active")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/honor-roll-rules/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/honor-roll-rules/form"))
                .andExpect(content().string(containsString("New honor roll rule")))
                .andExpect(content().string(containsString("Min GPA")));
    }

    @Test void editFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/honor-roll-rules/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/honor-roll-rules/form"))
                .andExpect(content().string(containsString("Edit honor roll rule")))
                .andExpect(content().string(containsString("Gold Honor Roll")));
    }

    @Test void editOfAMissingRuleRedirectsToTheList() throws Exception {
        Mockito.when(honorRollRuleService.findById(99L)).thenReturn(Optional.empty());
        mvc.perform(get("/superadmin/honor-roll-rules/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/honor-roll-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Silver Honor Roll")
                        .param("minGpa", "3.00")
                        .param("minGradePercentage", "85.00")
                        .param("isWeighted", "true")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"))
                .andExpect(flash().attribute("message", "Honor roll rule created."));

        var captor = ArgumentCaptor.forClass(SstsHonorRollRule.class);
        Mockito.verify(honorRollRuleService).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Silver Honor Roll");
        assertThat(captor.getValue().getMinGpa()).isEqualByComparingTo("3.00");
        assertThat(captor.getValue().getMinGradePercentage()).isEqualByComparingTo("85.00");
        assertThat(captor.getValue().isIsWeighted()).isTrue();
        assertThat(captor.getValue().isIsActive()).isTrue();
    }

    @Test void createWithoutAMinimumGpaRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/honor-roll-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Silver Honor Roll"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules/new"))
                .andExpect(flash().attribute("error", "Minimum GPA must be filled in."));
        Mockito.verify(honorRollRuleService, Mockito.never()).save(any());
    }

    @Test void createWithABlankNameRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/honor-roll-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "   ")
                        .param("minGpa", "3.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules/new"))
                .andExpect(flash().attribute("error", "Name must be filled in."));
        Mockito.verify(honorRollRuleService, Mockito.never()).save(any());
    }

    @Test void createRejectsAGpaAboveFiveBeforeReachingTheDatabase() throws Exception {
        // The controller mirrors chk_ssts_honor_roll_rules_min_gpa, so a value the
        // CHECK would refuse is a readable flash rather than a bare 500.
        mvc.perform(post("/superadmin/honor-roll-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Platinum Honor Roll")
                        .param("minGpa", "5.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules/new"))
                .andExpect(flash().attribute("error", "Minimum GPA must be between 0 and 5."));
        Mockito.verify(honorRollRuleService, Mockito.never()).save(any());
    }

    @Test void createRejectsAPercentageAboveOneHundred() throws Exception {
        mvc.perform(post("/superadmin/honor-roll-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Platinum Honor Roll")
                        .param("minGpa", "4.00")
                        .param("minGradePercentage", "120.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules/new"))
                .andExpect(flash().attribute("error", "Minimum grade percentage must be between 0 and 100."));
        Mockito.verify(honorRollRuleService, Mockito.never()).save(any());
    }

    @Test void createAcceptsAnAbsentMinimumGradePercentage() throws Exception {
        // An empty optional input is submitted as "", which Spring binds to null,
        // and chk_ssts_honor_roll_rules_min_grade allows NULL -- a GPA-only scale
        // must not be forced to invent a percentage.
        mvc.perform(post("/superadmin/honor-roll-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Gold Honor Roll")
                        .param("minGpa", "3.50")
                        .param("minGradePercentage", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"));

        var captor = ArgumentCaptor.forClass(SstsHonorRollRule.class);
        Mockito.verify(honorRollRuleService).save(captor.capture());
        assertThat(captor.getValue().getMinGradePercentage()).isNull();
    }

    @Test void createRejectsAClientSuppliedIdAndTimestamps() throws Exception {
        // The @InitBinder("rule") deny-list removes id/createdAt/updatedAt, so a
        // crafted POST cannot pin the insert onto an existing row or backdate it.
        mvc.perform(post("/superadmin/honor-roll-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Gold Honor Roll")
                        .param("minGpa", "3.50")
                        .param("id", "42")
                        .param("createdAt", "2020-01-01T00:00:00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"));

        var captor = ArgumentCaptor.forClass(SstsHonorRollRule.class);
        Mockito.verify(honorRollRuleService).save(captor.capture());
        assertThat(captor.getValue().getId()).as("id must not be mass-assignable").isNull();
        assertThat(captor.getValue().getCreatedAt()).as("createdAt must not be mass-assignable").isNull();
    }

    @Test void updateRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/honor-roll-rules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Platinum Honor Roll")
                        .param("minGpa", "4.00")
                        .param("minGradePercentage", "95.00")
                        .param("isWeighted", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"))
                .andExpect(flash().attribute("message", "Honor roll rule updated."));

        var captor = ArgumentCaptor.forClass(SstsHonorRollRule.class);
        Mockito.verify(honorRollRuleService).save(captor.capture());
        assertThat(captor.getValue().getId())
                .as("update must save the loaded row, not the id-less bound form")
                .isEqualTo(1L);
        assertThat(captor.getValue().getName()).isEqualTo("Platinum Honor Roll");
        assertThat(captor.getValue().getMinGpa()).isEqualByComparingTo("4.00");
        assertThat(captor.getValue().isIsWeighted()).isTrue();
    }

    @Test void updateOfAMissingRuleRedirectsToTheList() throws Exception {
        Mockito.when(honorRollRuleService.findById(99L)).thenReturn(Optional.empty());
        mvc.perform(post("/superadmin/honor-roll-rules/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Platinum Honor Roll")
                        .param("minGpa", "4.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"));
        Mockito.verify(honorRollRuleService, Mockito.never()).save(any());
    }

    @Test void updateWithAnInvalidGpaRedirectsBackToTheEditForm() throws Exception {
        mvc.perform(post("/superadmin/honor-roll-rules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Gold Honor Roll")
                        .param("minGpa", "9.99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules/1/edit"))
                .andExpect(flash().attribute("error", "Minimum GPA must be between 0 and 5."));
        Mockito.verify(honorRollRuleService, Mockito.never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/honor-roll-rules/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"))
                .andExpect(flash().attribute("message", "Honor roll rule deleted."));
        Mockito.verify(honorRollRuleService).deleteById(1L);
    }

    @Test void deleteOfAMissingRuleNeverCallsTheRepository() throws Exception {
        Mockito.when(honorRollRuleService.findById(99L)).thenReturn(Optional.empty());
        mvc.perform(post("/superadmin/honor-roll-rules/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"))
                .andExpect(flash().attribute("error", "Honor roll rule not found."));
        Mockito.verify(honorRollRuleService, Mockito.never()).deleteById(eq(99L));
    }

    @Test void aDeleteThatTheDatabaseRefusesBecomesAFlashError() throws Exception {
        Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("fk"))
                .when(honorRollRuleService).deleteById(1L);
        mvc.perform(post("/superadmin/honor-roll-rules/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/honor-roll-rules"))
                .andExpect(flash().attributeExists("error"));
    }
}
