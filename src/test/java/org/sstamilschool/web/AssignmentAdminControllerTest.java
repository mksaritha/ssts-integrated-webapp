package org.sstamilschool.web;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.AssignmentAdminController;
import org.sstamilschool.model.SstsAssignment;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsAssignmentCategory;
import org.sstamilschool.service.AssignmentService;
import org.sstamilschool.service.SectionService;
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
 * Mirrors RoleAdminControllerTest for the /superadmin/assignments module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter
 * chain is not exercised here -- @PreAuthorize on the controller still denies
 * anonymous and non-super-admin users (the saved-request redirect lives in the
 * real filter chain, verified elsewhere).
 *
 * <p>CommonModelAdvice is a @ControllerAdvice and IS loaded by every slice,
 * so a {@code FeatureFlagService} bean is required.
 */
@WebMvcTest(AssignmentAdminController.class)
@Import(TestSecurityConfig.class)
class AssignmentAdminControllerTest {

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean AssignmentService assignmentService;
    @MockitoBean SectionService sectionService;
    @MockitoBean AssignmentCategoryService assignmentCategoryService;

    private SstsSection section1;
    private SstsAssignmentCategory category1;
    private SstsAssignment assignment1;

    @BeforeEach
    void setup() {
        section1 = new SstsSection();
        section1.setId(1L);
        section1.setRoom("Math 101");

        category1 = new SstsAssignmentCategory();
        category1.setId(1L);
        category1.setName("Homework");

        assignment1 = new SstsAssignment();
        assignment1.setId(1L);
        assignment1.setSection(section1);
        assignment1.setTitle("Homework 1");
        assignment1.setDescription("First homework");
        assignment1.setDueDate(LocalDateTime.of(2026, 12, 31, 23, 59));
        assignment1.setMaxPoints(100.0);
        assignment1.setCategory(category1);
        assignment1.setWeight(1.0);
        assignment1.setIsPublished(true);
        assignment1.setActive(true);

        Mockito.when(assignmentService.findAll()).thenReturn(List.of(assignment1));
        Mockito.when(assignmentService.findById(1L)).thenReturn(java.util.Optional.of(assignment1));
        Mockito.when(assignmentService.save(any())).thenReturn(assignment1);
        Mockito.when(sectionService.findAll()).thenReturn(List.of(section1));
        Mockito.when(assignmentCategoryService.findAll()).thenReturn(List.of(category1));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/assignments"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/assignments").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/assignments").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignments/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove the data actually reached the response.
                .andExpect(content().string(containsString("Homework 1")))
                .andExpect(content().string(containsString("Math 101")))
                .andExpect(content().string(containsString("Homework")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/assignments/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignments/form"))
                .andExpect(content().string(containsString("New assignment")))
                .andExpect(content().string(containsString("Section")))
                .andExpect(content().string(containsString("Category")));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/assignments")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("section.id", "1")
                        .param("title", "Quiz 1")
                        .param("category.id", "1")
                        .param("maxPoints", "50.00")
                        .param("weight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));
        Mockito.verify(assignmentService).save(any());
    }

    @Test void createWithMissingSectionRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/assignments")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("title", "Quiz 1")
                        .param("category.id", "1")
                        .param("maxPoints", "50.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments/new"));
        Mockito.verify(assignmentService, Mockito.never()).save(any());
    }

    @Test void createWithMissingCategoryRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/assignments")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("section.id", "1")
                        .param("title", "Quiz 1")
                        .param("maxPoints", "50.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments/new"));
        Mockito.verify(assignmentService, Mockito.never()).save(any());
    }

    @Test void createWithInvalidMaxPointsRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/assignments")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("section.id", "1")
                        .param("title", "Quiz 1")
                        .param("category.id", "1")
                        .param("maxPoints", "0")
                        .param("weight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments/new"));
        Mockito.verify(assignmentService, Mockito.never()).save(any());
    }

    @Test void createWithNegativeWeightRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/assignments")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("section.id", "1")
                        .param("title", "Quiz 1")
                        .param("category.id", "1")
                        .param("maxPoints", "50.00")
                        .param("weight", "-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments/new"));
        Mockito.verify(assignmentService, Mockito.never()).save(any());
    }

    @Test void createRejectsMassAssignedId() throws Exception {
        // The @InitBinder("assignment") deny-list includes "id", so a crafted
        // id param on the CREATE path cannot set the id.
        mvc.perform(post("/superadmin/assignments")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "999")
                        .param("section.id", "1")
                        .param("title", "Quiz 1")
                        .param("category.id", "1")
                        .param("maxPoints", "50.00")
                        .param("weight", "1.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));

        var captor = ArgumentCaptor.forClass(SstsAssignment.class);
        Mockito.verify(assignmentService).save(captor.capture());
        assertThat(captor.getValue().getId())
                .as("id must not be mass-assignable on create")
                .isNull();
    }

    @Test void editFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/assignments/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignments/form"))
                .andExpect(content().string(containsString("Edit assignment")))
                .andExpect(content().string(containsString("Homework 1")));
    }

    @Test void editMissingIdRedirectsToList() throws Exception {
        Mockito.when(assignmentService.findById(99L)).thenReturn(java.util.Optional.empty());
        mvc.perform(get("/superadmin/assignments/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));
    }

    @Test void updateWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/assignments/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("section.id", "1")
                        .param("title", "Homework 1 Updated")
                        .param("category.id", "1")
                        .param("maxPoints", "75.00")
                        .param("weight", "1.50")
                        .param("isPublished", "true")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));
        Mockito.verify(assignmentService).save(any());
    }

    @Test void updateWithMissingSectionRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/assignments/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("title", "Homework 1 Updated")
                        .param("category.id", "1")
                        .param("maxPoints", "75.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments/1/edit"));
        Mockito.verify(assignmentService, Mockito.never()).save(any());
    }

    @Test void updateRejectsMassAssignedId() throws Exception {
        // The @InitBinder("assignment") deny-list includes "id", so a crafted
        // id param on the UPDATE path cannot change the id.
        mvc.perform(post("/superadmin/assignments/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "999")
                        .param("section.id", "1")
                        .param("title", "Homework 1 Updated")
                        .param("category.id", "1")
                        .param("maxPoints", "75.00")
                        .param("weight", "1.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));

        var captor = ArgumentCaptor.forClass(SstsAssignment.class);
        Mockito.verify(assignmentService).save(captor.capture());
        // The id should remain the original one, not the posted one
        assertThat(captor.getValue().getId())
                .as("id must not be mass-assignable on update")
                .isEqualTo(1L);
    }

    @Test void deleteRedirectsToList() throws Exception {
        Mockito.when(assignmentService.findById(1L)).thenReturn(java.util.Optional.of(assignment1));
        mvc.perform(post("/superadmin/assignments/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));
        Mockito.verify(assignmentService).deleteById(1L);
    }

    @Test void deleteMissingIdShowsError() throws Exception {
        Mockito.when(assignmentService.findById(99L)).thenReturn(java.util.Optional.empty());
        mvc.perform(post("/superadmin/assignments/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));
        Mockito.verify(assignmentService, Mockito.never()).deleteById(any());
    }

    @Test void deleteWithDataIntegrityViolationShowsError() throws Exception {
        Mockito.when(assignmentService.findById(1L)).thenReturn(java.util.Optional.of(assignment1));
        Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("FK violation"))
                .when(assignmentService).deleteById(1L);

        mvc.perform(post("/superadmin/assignments/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignments"));
    }
}