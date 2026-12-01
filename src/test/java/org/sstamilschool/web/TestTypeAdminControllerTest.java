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

import org.sstamilschool.controller.TestTypeAdminController;
import org.sstamilschool.model.SstsTestType;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.TestTypeService;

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
 * /superadmin/test-types module. TestSecurityConfig permitAll's every URL, so
 * the real SecurityConfig filter chain is not exercised here -- @PreAuthorize on
 * the controller still denies anonymous and non-super-admin users (the
 * saved-request redirect lives in the real filter chain, verified elsewhere).
 *
 * <p>The mock is registered under the bean name "testTypeService" (matching the
 * production @Service bean name) rather than relying on the default field-name
 * fallback, which Spring's override-based @MockitoBean does not apply when
 * adding a brand-new bean in a slice context.
 */
@WebMvcTest(TestTypeAdminController.class)
@Import(TestSecurityConfig.class)
class TestTypeAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean(name = "testTypeService") TestTypeService testTypeService;

    private SstsTestType stored;

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @BeforeEach
    void setup() {
        stored = new SstsTestType();
        stored.setId(1L);
        stored.setName("SAT");
        stored.setDescription("Scholastic Assessment Test");
        stored.setIsActive(true);

        Mockito.when(testTypeService.findAll()).thenReturn(List.of(stored));
        Mockito.when(testTypeService.findById(1L)).thenReturn(Optional.of(stored));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/test-types"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/test-types").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/test-types").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/test-types/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove the row (and the shared delete-confirm script)
                // actually reached the response, not just that the view name
                // resolved.
                .andExpect(content().string(containsString("SAT")))
                .andExpect(content().string(containsString("Scholastic Assessment Test")))
                .andExpect(content().string(containsString("Active")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listRendersTheDeactivatedLabelForAnInactiveRow() throws Exception {
        stored.setIsActive(false);

        mvc.perform(get("/superadmin/test-types").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Deactivated")));
    }

    @Test void listRendersTheEmptyState() throws Exception {
        Mockito.when(testTypeService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/test-types").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/test-types/list"))
                .andExpect(content().string(containsString("No test types yet")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/test-types/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/test-types/form"))
                .andExpect(content().string(containsString("New test type")))
                .andExpect(content().string(containsString("name=\"name\"")))
                .andExpect(content().string(containsString("name=\"isActive\"")));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/test-types")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "ACT")
                        .param("description", "American College Testing")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types"))
                .andExpect(flash().attribute("message", "Test type created."));

        var captor = ArgumentCaptor.forClass(SstsTestType.class);
        Mockito.verify(testTypeService).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("ACT");
        assertThat(captor.getValue().getDescription()).isEqualTo("American College Testing");
        assertThat(captor.getValue().isIsActive()).isTrue();
    }

    @Test void createTrimsTheName() throws Exception {
        mvc.perform(post("/superadmin/test-types")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "  State Assessment  "))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsTestType.class);
        Mockito.verify(testTypeService).save(captor.capture());
        // "State Assessment" and "State Assessment " are two distinct strings to
        // uq_ssts_test_types_name, so the trailing space is trimmed rather than
        // stored as a near-duplicate the school cannot add again.
        assertThat(captor.getValue().getName()).isEqualTo("State Assessment");
    }

    @Test void createWithBlankNameRedirectsWithError() throws Exception {
        // The controller's validate() guard short-circuits before the service is
        // reached, so nothing is saved for a missing/blank name.
        mvc.perform(post("/superadmin/test-types")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types/new"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(testTypeService, Mockito.never()).save(any());
    }

    @Test void createWithAnOverlongNameRedirectsWithError() throws Exception {
        // maxlength="100" is client-side only, so the column limit is re-checked
        // server-side instead of letting the INSERT fail as a 500.
        mvc.perform(post("/superadmin/test-types")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "a".repeat(101)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types/new"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(testTypeService, Mockito.never()).save(any());
    }

    @Test void createRejectsADuplicateNameAsAMessage() throws Exception {
        // uq_ssts_test_types_name is the real guarantee and there is no
        // service-side pre-check, so the constraint violation is translated into
        // a flash message rather than a bare 500.
        Mockito.when(testTypeService.save(any()))
                .thenThrow(new DataIntegrityViolationException("uq_ssts_test_types_name"));

        mvc.perform(post("/superadmin/test-types")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "SAT"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types/new"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void createRejectsAClientSuppliedId() throws Exception {
        // The @InitBinder("testType") deny-list includes "id", so a crafted id on
        // the create path cannot overwrite an existing row.
        mvc.perform(post("/superadmin/test-types")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "1")
                        .param("name", "ACT"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsTestType.class);
        Mockito.verify(testTypeService).save(captor.capture());
        assertThat(captor.getValue().getId())
                .as("id must not be mass-assignable on create")
                .isNull();
    }

    @Test void anUncheckedActiveBoxStoresAnInactiveRow() throws Exception {
        // An unchecked checkbox is ABSENT from the POST, and the entity default
        // is active -- so this pins that absence means "off" rather than leaving
        // the default standing in.
        mvc.perform(post("/superadmin/test-types")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "ACT"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsTestType.class);
        Mockito.verify(testTypeService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void editFormRendersTheExistingRow() throws Exception {
        mvc.perform(get("/superadmin/test-types/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/test-types/form"))
                .andExpect(content().string(containsString("Edit test type")))
                .andExpect(content().string(containsString("Scholastic Assessment Test")));
    }

    @Test void editOfAMissingTestTypeRedirectsToTheList() throws Exception {
        Mockito.when(testTypeService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/test-types/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types"));
    }

    @Test void updateRedirectsToListAndKeepsTheRowIdentity() throws Exception {
        mvc.perform(post("/superadmin/test-types/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "SAT (US)")
                        .param("description", "Updated description"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types"))
                .andExpect(flash().attribute("message", "Test type updated."));

        var captor = ArgumentCaptor.forClass(SstsTestType.class);
        Mockito.verify(testTypeService).save(captor.capture());
        // Update loads the stored row and copies onto it, so the save is the SAME
        // row rather than a duplicate inserted from the form object.
        assertThat(captor.getValue().getId()).isEqualTo(1L);
        assertThat(captor.getValue().getName()).isEqualTo("SAT (US)");
        assertThat(captor.getValue().getDescription()).isEqualTo("Updated description");
    }

    @Test void updateCanDeactivateARow() throws Exception {
        mvc.perform(post("/superadmin/test-types/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "SAT"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsTestType.class);
        Mockito.verify(testTypeService).save(captor.capture());
        // The stored row was active; leaving the box unticked must switch it off,
        // not fall back to the entity default of active.
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void updateRejectsAClientSuppliedId() throws Exception {
        // The bound form object has no identity (denied by the binder); the id
        // that gets saved is the one re-read from the path.
        mvc.perform(post("/superadmin/test-types/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "2")
                        .param("name", "SAT"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsTestType.class);
        Mockito.verify(testTypeService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test void updateWithBlankNameRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/test-types/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", " "))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types/1/edit"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(testTypeService, Mockito.never()).save(any());
    }

    @Test void updateOfAMissingTestTypeReportsNotFoundAndSavesNothing() throws Exception {
        Mockito.when(testTypeService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/test-types/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "SAT"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types"))
                .andExpect(flash().attribute("error", "Test type not found."));
        Mockito.verify(testTypeService, Mockito.never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/test-types/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types"))
                .andExpect(flash().attribute("message", "Test type deleted."));
        Mockito.verify(testTypeService).deleteById(1L);
    }

    @Test void deleteOfAMissingTestTypeReportsNotFoundAndDeletesNothing() throws Exception {
        Mockito.when(testTypeService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/test-types/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types"))
                .andExpect(flash().attribute("error", "Test type not found."));
        Mockito.verify(testTypeService, Mockito.never()).deleteById(eq(99L));
    }

    @Test void deleteOfAReferencedTestTypeIsRefusedAsAMessage() throws Exception {
        // fk_ssts_test_scores_test_type is ON DELETE RESTRICT, so a test type
        // with recorded scores cannot be deleted -- the message points at
        // deactivation instead of surfacing a raw constraint error.
        Mockito.doThrow(new DataIntegrityViolationException("fk_ssts_test_scores_test_type"))
                .when(testTypeService).deleteById(1L);

        mvc.perform(post("/superadmin/test-types/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/test-types"))
                .andExpect(flash().attributeExists("error"));
    }
}