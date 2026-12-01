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

import org.sstamilschool.controller.AssignmentCategoryAdminController;
import org.sstamilschool.model.SstsAssignmentCategory;
import org.sstamilschool.service.AssignmentCategoryService;
import org.sstamilschool.service.FeatureFlagService;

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
 * Mirrors RoleAdminControllerTest / TruancyRuleAdminControllerTest for the
 * /superadmin/assignment-categories module. TestSecurityConfig permitAll's every
 * URL, so the real SecurityConfig filter chain is not exercised here --
 * @PreAuthorize on the controller still denies anonymous and non-super-admin
 * users (the saved-request redirect lives in the real filter chain, verified
 * elsewhere).
 */
@WebMvcTest(AssignmentCategoryAdminController.class)
@Import(TestSecurityConfig.class)
class AssignmentCategoryAdminControllerTest {

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean AssignmentCategoryService assignmentCategoryService;

    private SstsAssignmentCategory category(Long id) {
        SstsAssignmentCategory category = new SstsAssignmentCategory();
        category.setId(id);
        category.setName("Homework");
        category.setDefaultWeight(1.00d);
        category.setIsActive(true);
        return category;
    }

    @BeforeEach
    void setup() {
        SstsAssignmentCategory stored = category(1L);
        Mockito.when(assignmentCategoryService.findAll()).thenReturn(List.of(stored));
        Mockito.when(assignmentCategoryService.findById(1L)).thenReturn(Optional.of(stored));
        Mockito.when(assignmentCategoryService.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/assignment-categories"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/assignment-categories").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/assignment-categories").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignment-categories/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove the category values (and the shared delete-confirm
                // script) actually reached the response.
                .andExpect(content().string(containsString("Assignment Categories")))
                .andExpect(content().string(containsString("Default Weight")))
                .andExpect(content().string(containsString("Homework")))
                .andExpect(content().string(containsString("Active")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listShowsTheEmptyStateWhenThereAreNoCategories() throws Exception {
        Mockito.when(assignmentCategoryService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/assignment-categories").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No assignment categories yet")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/assignment-categories/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignment-categories/form"))
                .andExpect(content().string(containsString("New assignment category")))
                .andExpect(content().string(containsString("Default weight")));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/assignment-categories")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Quiz")
                        .param("defaultWeight", "0.50")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        var captor = ArgumentCaptor.forClass(SstsAssignmentCategory.class);
        Mockito.verify(assignmentCategoryService).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Quiz");
        assertThat(captor.getValue().getDefaultWeight()).isEqualTo(0.50d);
        assertThat(captor.getValue().isIsActive()).isTrue();
        // id is on the binder deny-list, so a create can never set its own key.
        assertThat(captor.getValue().getId()).isNull();
    }

    @Test void createWithAnUncheckedActiveBoxStoresTheCategoryInactive() throws Exception {
        // An unticked box is ABSENT from the POST, so the entity binder leaves
        // isActive at its field default of true. This pins that the untick is
        // honoured rather than silently reading as active.
        mvc.perform(post("/superadmin/assignment-categories")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Participation")
                        .param("defaultWeight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        var captor = ArgumentCaptor.forClass(SstsAssignmentCategory.class);
        Mockito.verify(assignmentCategoryService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void createWithABlankNameRedirectsWithError() throws Exception {
        // Mirrors chk_ssts_assignment_categories_name_not_blank: the controller
        // catches it so a crafted POST gets a message, not a 500.
        mvc.perform(post("/superadmin/assignment-categories")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "   ")
                        .param("defaultWeight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories/new"));

        Mockito.verify(assignmentCategoryService, Mockito.never()).save(any());
    }

    @Test void createMissingValuesRedirectWithError() throws Exception {
        mvc.perform(post("/superadmin/assignment-categories")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories/new"));

        Mockito.verify(assignmentCategoryService, Mockito.never()).save(any());
    }

    @Test void createRejectsANonPositiveWeight() throws Exception {
        // Mirrors chk_ssts_assignment_categories_default_weight (weight > 0). A
        // primitive double binds 0.0 when the param is absent, so this also covers
        // an omitted field.
        mvc.perform(post("/superadmin/assignment-categories")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Quiz")
                        .param("defaultWeight", "0"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories/new"));

        Mockito.verify(assignmentCategoryService, Mockito.never()).save(any());
    }

    @Test void createRejectsAnOverlongName() throws Exception {
        String tooLong = "a".repeat(101);
        mvc.perform(post("/superadmin/assignment-categories")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", tooLong)
                        .param("defaultWeight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories/new"));

        Mockito.verify(assignmentCategoryService, Mockito.never()).save(any());
    }

    @Test void createCatchesAConstraintViolationAsAFlashError() throws Exception {
        // uq_ssts_assignment_categories_name is a race, not a pre-check: the
        // database is the only thing that can catch it.
        Mockito.when(assignmentCategoryService.save(any()))
                .thenThrow(new DataIntegrityViolationException("uq_ssts_assignment_categories_name"));

        mvc.perform(post("/superadmin/assignment-categories")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Homework")
                        .param("defaultWeight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories/new"));
    }

    @Test void editRendersTheStoredCategory() throws Exception {
        mvc.perform(get("/superadmin/assignment-categories/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignment-categories/form"))
                .andExpect(content().string(containsString("Edit assignment category")))
                .andExpect(content().string(containsString("Homework")));
    }

    @Test void editOfAMissingCategoryRedirectsToList() throws Exception {
        Mockito.when(assignmentCategoryService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/assignment-categories/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));
    }

    @Test void updateCopiesOntoTheStoredRowAndRedirects() throws Exception {
        mvc.perform(post("/superadmin/assignment-categories/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Classwork")
                        .param("defaultWeight", "2.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        var captor = ArgumentCaptor.forClass(SstsAssignmentCategory.class);
        Mockito.verify(assignmentCategoryService).save(captor.capture());
        SstsAssignmentCategory saved = captor.getValue();
        // The saved row KEEPS its identity -- the update copies onto the row it
        // re-read by id, it never saves the id-less bound form object.
        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(saved.getName()).isEqualTo("Classwork");
        assertThat(saved.getDefaultWeight()).isEqualTo(2.50d);
        // The checkbox was absent from the POST. That must store false, not leave
        // the entity's own default of true.
        assertThat(saved.isIsActive()).isFalse();
    }

    @Test void updateActivatesACategoryThatWasInactive() throws Exception {
        // The other half of the untick test above: ticking the box must store
        // true, so the pair proves the checkbox works in BOTH directions.
        SstsAssignmentCategory inactive = category(1L);
        inactive.setIsActive(false);
        Mockito.when(assignmentCategoryService.findById(1L)).thenReturn(Optional.of(inactive));

        mvc.perform(post("/superadmin/assignment-categories/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Homework")
                        .param("defaultWeight", "1.00")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        var captor = ArgumentCaptor.forClass(SstsAssignmentCategory.class);
        Mockito.verify(assignmentCategoryService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isTrue();
    }

    @Test void updateRejectsAClientSuppliedId() throws Exception {
        // The @InitBinder("category") deny-list includes "id", so a crafted id param
        // cannot retarget the save onto another row.
        mvc.perform(post("/superadmin/assignment-categories/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "42")
                        .param("name", "Homework")
                        .param("defaultWeight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        var captor = ArgumentCaptor.forClass(SstsAssignmentCategory.class);
        Mockito.verify(assignmentCategoryService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test void updateWithABlankNameRedirectsBackToTheForm() throws Exception {
        mvc.perform(post("/superadmin/assignment-categories/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "")
                        .param("defaultWeight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories/1/edit"));

        Mockito.verify(assignmentCategoryService, Mockito.never()).save(any());
    }

    @Test void updateOfAMissingCategoryRedirectsToList() throws Exception {
        Mockito.when(assignmentCategoryService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/assignment-categories/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Homework")
                        .param("defaultWeight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        Mockito.verify(assignmentCategoryService, Mockito.never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/assignment-categories/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        Mockito.verify(assignmentCategoryService).deleteById(1L);
    }

    @Test void deleteOfAMissingCategoryDoesNotTouchTheRepository() throws Exception {
        Mockito.when(assignmentCategoryService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/assignment-categories/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));

        Mockito.verify(assignmentCategoryService, Mockito.never()).deleteById(eq(99L));
    }

    @Test void deleteOfACategoryStillUsedByAnAssignmentIsRefused() throws Exception {
        // ssts_assignments.category_id is ON DELETE RESTRICT, so the database
        // refuses and the controller reports it instead of 500ing.
        Mockito.doThrow(new DataIntegrityViolationException("fk_ssts_assignments_category"))
                .when(assignmentCategoryService).deleteById(1L);

        mvc.perform(post("/superadmin/assignment-categories/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-categories"));
    }
}