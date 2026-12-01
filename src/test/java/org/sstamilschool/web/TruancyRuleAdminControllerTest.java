package org.sstamilschool.web;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.TruancyRuleAdminController;
import org.sstamilschool.model.SstsTruancyRule;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.TruancyRuleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Mirrors RoleAdminControllerTest for the /superadmin/truancy-rules module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter
 * chain is not exercised here -- @PreAuthorize on the controller still denies
 * anonymous and non-super-admin users (the saved-request redirect lives in the
 * real filter chain, verified elsewhere).
 */
@WebMvcTest(TruancyRuleAdminController.class)
@Import(TestSecurityConfig.class)
class TruancyRuleAdminControllerTest {

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean TruancyRuleService truancyRuleService;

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

    @BeforeEach
    void setup() {
        SstsTruancyRule stored = rule(1L);
        Mockito.when(truancyRuleService.findAll()).thenReturn(List.of(stored));
        Mockito.when(truancyRuleService.findById(1L)).thenReturn(Optional.of(stored));
        Mockito.when(truancyRuleService.save(any())).thenAnswer(call -> call.getArgument(0));
        Mockito.when(truancyRuleService.deleteById(1L)).thenReturn(true);
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/truancy-rules"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/truancy-rules").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/truancy-rules").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/truancy-rules/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove the rule values (and the shared delete-confirm
                // script) actually reached the response.
                .andExpect(content().string(containsString("Truancy Rules")))
                .andExpect(content().string(containsString("Threshold Days")))
                .andExpect(content().string(containsString(">16<")))
                .andExpect(content().string(containsString("Enabled")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listShowsTheEmptyStateWhenThereAreNoRules() throws Exception {
        Mockito.when(truancyRuleService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/truancy-rules").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No truancy rules yet")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/truancy-rules/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/truancy-rules/form"))
                .andExpect(content().string(containsString("New truancy rule")))
                .andExpect(content().string(containsString("Min age")));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/truancy-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "6")
                        .param("maxAge", "16")
                        .param("thresholdDays", "10")
                        .param("thresholdPeriodDays", "30")
                        .param("notificationEnabled", "true")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));

        var captor = ArgumentCaptor.forClass(SstsTruancyRule.class);
        Mockito.verify(truancyRuleService).save(captor.capture());
        assertThat(captor.getValue().getMaxAge()).isEqualTo(16);
        assertThat(captor.getValue().isNotificationEnabled()).isTrue();
        // id is on the binder deny-list, so a create can never set its own key.
        assertThat(captor.getValue().getId()).isNull();
    }

    @Test void createRejectsMaxAgeAtOrBelowMinAge() throws Exception {
        // Mirrors chk_ssts_truancy_rules_max_age (max_age > min_age): the
        // controller catches it so a crafted POST gets a message, not a 500.
        mvc.perform(post("/superadmin/truancy-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "16")
                        .param("maxAge", "6")
                        .param("thresholdDays", "10")
                        .param("thresholdPeriodDays", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules/new"));

        Mockito.verify(truancyRuleService, Mockito.never()).save(any());
    }

    @Test void createRejectsANonPositiveThreshold() throws Exception {
        mvc.perform(post("/superadmin/truancy-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "6")
                        .param("maxAge", "16")
                        .param("thresholdDays", "0")
                        .param("thresholdPeriodDays", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules/new"));

        Mockito.verify(truancyRuleService, Mockito.never()).save(any());
    }

    @Test void createRejectsANegativeMinAge() throws Exception {
        mvc.perform(post("/superadmin/truancy-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "-1")
                        .param("maxAge", "16")
                        .param("thresholdDays", "10")
                        .param("thresholdPeriodDays", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules/new"));

        Mockito.verify(truancyRuleService, Mockito.never()).save(any());
    }

    @Test void createWithNoValuesFallsBackToTheEntityDefaults() throws Exception {
        // The four numbers carry the schema defaults on the entity, so a POST
        // carrying none of them saves the documented default rule rather than
        // failing: ages 6-16, 10 unexcused days in a 30-day window.
        mvc.perform(post("/superadmin/truancy-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));

        var captor = ArgumentCaptor.forClass(SstsTruancyRule.class);
        Mockito.verify(truancyRuleService).save(captor.capture());
        SstsTruancyRule saved = captor.getValue();
        assertThat(saved.getMinAge()).isEqualTo(6);
        assertThat(saved.getMaxAge()).isEqualTo(16);
        assertThat(saved.getThresholdDays()).isEqualTo(10);
        assertThat(saved.getThresholdPeriodDays()).isEqualTo(30);
        // Both checkboxes were absent from the POST, which is the normal "off"
        // answer -- the entity's `= true` initializer must not survive it.
        assertThat(saved.isNotificationEnabled()).isFalse();
        assertThat(saved.isIsActive()).isFalse();
    }

    @Test void createCatchesAConstraintViolationAsAFlashError() throws Exception {
        Mockito.when(truancyRuleService.save(any()))
                .thenThrow(new DataIntegrityViolationException("chk_ssts_truancy_rules_max_age"));

        mvc.perform(post("/superadmin/truancy-rules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "6")
                        .param("maxAge", "16")
                        .param("thresholdDays", "10")
                        .param("thresholdPeriodDays", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules/new"));
    }

    @Test void editRendersTheStoredRule() throws Exception {
        mvc.perform(get("/superadmin/truancy-rules/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/truancy-rules/form"))
                .andExpect(content().string(containsString("Edit truancy rule")))
                // The entity exposes isActive as isIsActive()/setIsActive(), so the
                // template's ${rule.isActive} only works if SpEL resolves that
                // accessor -- the stored active row must come back ticked.
                .andExpect(content().string(containsString("name=\"isActive\"")))
                .andExpect(content().string(containsString("checked")))
                .andExpect(content().string(containsString("value=\"30\"")));
    }

    @Test void editOfAMissingRuleRedirectsToList() throws Exception {
        Mockito.when(truancyRuleService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/truancy-rules/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));
    }

    @Test void updateCopiesOntoTheStoredRowAndRedirects() throws Exception {
        mvc.perform(post("/superadmin/truancy-rules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "5")
                        .param("maxAge", "18")
                        .param("thresholdDays", "12")
                        .param("thresholdPeriodDays", "45"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));

        var captor = ArgumentCaptor.forClass(SstsTruancyRule.class);
        Mockito.verify(truancyRuleService).save(captor.capture());
        SstsTruancyRule saved = captor.getValue();
        // The saved row KEEPS its identity -- the update copies onto the row it
        // re-read by id, it never saves the id-less bound form object.
        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(saved.getMinAge()).isEqualTo(5);
        assertThat(saved.getMaxAge()).isEqualTo(18);
        assertThat(saved.getThresholdDays()).isEqualTo(12);
        assertThat(saved.getThresholdPeriodDays()).isEqualTo(45);
        // Both checkboxes were absent from the POST, which is the normal "off"
        // answer rather than an error.
        assertThat(saved.isNotificationEnabled()).isFalse();
        assertThat(saved.isIsActive()).isFalse();
    }

    @Test void updateRejectsAClientSuppliedId() throws Exception {
        // The @InitBinder("rule") deny-list includes "id", so a crafted id param
        // cannot retarget the save onto another row.
        mvc.perform(post("/superadmin/truancy-rules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "42")
                        .param("minAge", "6")
                        .param("maxAge", "16")
                        .param("thresholdDays", "10")
                        .param("thresholdPeriodDays", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));

        var captor = ArgumentCaptor.forClass(SstsTruancyRule.class);
        Mockito.verify(truancyRuleService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test void updateWithInvalidValuesRedirectsBackToTheForm() throws Exception {
        mvc.perform(post("/superadmin/truancy-rules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "16")
                        .param("maxAge", "6")
                        .param("thresholdDays", "10")
                        .param("thresholdPeriodDays", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules/1/edit"));

        Mockito.verify(truancyRuleService, Mockito.never()).save(any());
    }

    @Test void updateOfAMissingRuleRedirectsToList() throws Exception {
        Mockito.when(truancyRuleService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/truancy-rules/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("minAge", "6")
                        .param("maxAge", "16")
                        .param("thresholdDays", "10")
                        .param("thresholdPeriodDays", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));

        Mockito.verify(truancyRuleService, Mockito.never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/truancy-rules/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));

        Mockito.verify(truancyRuleService).deleteById(1L);
    }

    @Test void deleteOfAMissingRuleStillRedirectsToList() throws Exception {
        Mockito.when(truancyRuleService.deleteById(99L)).thenReturn(false);

        mvc.perform(post("/superadmin/truancy-rules/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/truancy-rules"));

        Mockito.verify(truancyRuleService).deleteById(eq(99L));
    }
}