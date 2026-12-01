package org.sstamilschool.web;

import java.time.LocalDateTime;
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

import org.sstamilschool.controller.CourseAdminController;
import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.service.CourseService;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Mirrors RoleAdminControllerTest for the /superadmin/courses module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter
 * chain is not exercised here -- @PreAuthorize on the controller still denies
 * anonymous and non-super-admin users (the saved-request redirect lives in the
 * real filter chain, verified elsewhere).
 */
@WebMvcTest(CourseAdminController.class)
@Import(TestSecurityConfig.class)
class CourseAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean CourseService courseService;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        SstsCourse course = new SstsCourse();
        course.setId(1L);
        course.setCode("TAM101");
        course.setName("Introduction to Tamil");
        course.setSubject("Tamil language");
        course.setCredits(1.00);
        course.setLevel("Beginner");
        course.setPrerequisites("None");
        course.setIsActive(true);

        Mockito.when(courseService.findAll()).thenReturn(List.of(course));
        Mockito.when(courseService.findById(1L)).thenReturn(Optional.of(course));
        Mockito.when(courseService.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/courses"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/courses").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/courses").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/courses/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove every column reached the response (including
                // the double and the isIsActive boolean property) and that the
                // shared delete-confirm script is included.
                .andExpect(content().string(containsString("TAM101")))
                .andExpect(content().string(containsString("Introduction to Tamil")))
                .andExpect(content().string(containsString("Tamil language")))
                .andExpect(content().string(containsString("1.00")))
                .andExpect(content().string(containsString("Beginner")))
                .andExpect(content().string(containsString("Active")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listShowsTheEmptyState() throws Exception {
        Mockito.when(courseService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/courses").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No courses yet")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/courses/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/courses/form"))
                .andExpect(content().string(containsString("New course")))
                .andExpect(content().string(containsString("Course name")))
                .andExpect(content().string(containsString("Prerequisites")));
    }

    @Test void editFormRendersTheExistingCourse() throws Exception {
        mvc.perform(get("/superadmin/courses/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/courses/form"))
                .andExpect(content().string(containsString("Edit course")))
                .andExpect(content().string(containsString("TAM101")))
                .andExpect(content().string(containsString("Introduction to Tamil")));
    }

    @Test void editOfAMissingCourseRedirectsToTheList() throws Exception {
        Mockito.when(courseService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/courses/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language")
                        .param("credits", "1.50")
                        .param("level", "Beginner")
                        .param("prerequisites", "None")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"))
                .andExpect(flash().attributeExists("message"));

        var captor = ArgumentCaptor.forClass(SstsCourse.class);
        Mockito.verify(courseService).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("TAM101");
        assertThat(captor.getValue().getName()).isEqualTo("Introduction to Tamil");
        assertThat(captor.getValue().getSubject()).isEqualTo("Tamil language");
        assertThat(captor.getValue().getCredits()).isEqualTo(1.50);
        assertThat(captor.getValue().getLevel()).isEqualTo("Beginner");
        assertThat(captor.getValue().getPrerequisites()).isEqualTo("None");
        assertThat(captor.getValue().isIsActive()).isTrue();
    }

    @Test void createWithAnUntickIsActiveSavesTheCourseInactive() throws Exception {
        // An unchecked checkbox is absent from the POST. Left to the binder the
        // course would keep SstsCourse's isActive = true default, so the admin's
        // "deactivate on create" would silently do nothing.
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"));

        var captor = ArgumentCaptor.forClass(SstsCourse.class);
        Mockito.verify(courseService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void createWithBlankCreditsFallsBackToTheDefaultInsteadOfFailingToBind() throws Exception {
        // credits is a primitive double and is on the binder deny-list, so a
        // blank posts the entity default rather than a binding failure.
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language")
                        .param("credits", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"));

        var captor = ArgumentCaptor.forClass(SstsCourse.class);
        Mockito.verify(courseService).save(captor.capture());
        assertThat(captor.getValue().getCredits()).isEqualTo(1.00);
    }

    @Test void createRejectsAMissingCodeWithoutCallingTheService() throws Exception {
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses/new"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(courseService, Mockito.never()).save(any());
    }

    @Test void createRejectsCreditsBelowTheMinimum() throws Exception {
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language")
                        .param("credits", "0"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses/new"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(courseService, Mockito.never()).save(any());
    }

    @Test void createRejectsCreditsWithMoreThanTwoDecimalPlaces() throws Exception {
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language")
                        .param("credits", "1.234"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses/new"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(courseService, Mockito.never()).save(any());
    }

    @Test void createRejectsAnOverlongCode() throws Exception {
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "C".repeat(21))
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses/new"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(courseService, Mockito.never()).save(any());
    }

    @Test void createTurnsADuplicateCodeConstraintViolationIntoAFlashError() throws Exception {
        Mockito.when(courseService.save(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value"));

        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses/new"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void createRejectsAClientSuppliedId() throws Exception {
        // The @InitBinder("course") deny-list includes "id", so a crafted POST
        // cannot choose the key the row is written under.
        mvc.perform(post("/superadmin/courses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "4242")
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"));

        var captor = ArgumentCaptor.forClass(SstsCourse.class);
        Mockito.verify(courseService).save(captor.capture());
        assertThat(captor.getValue().getId()).isNull();
    }

    @Test void updateRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/courses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM102")
                        .param("name", "Intermediate Tamil")
                        .param("subject", "Tamil language")
                        .param("credits", "2.00")
                        .param("level", "Intermediate"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"))
                .andExpect(flash().attributeExists("message"));

        var captor = ArgumentCaptor.forClass(SstsCourse.class);
        Mockito.verify(courseService).save(captor.capture());
        SstsCourse saved = captor.getValue();
        assertThat(saved.getId()).as("update must keep the loaded row's id").isEqualTo(1L);
        assertThat(saved.getCode()).isEqualTo("TAM102");
        assertThat(saved.getName()).isEqualTo("Intermediate Tamil");
        assertThat(saved.getCredits()).isEqualTo(2.00);
        assertThat(saved.getLevel()).isEqualTo("Intermediate");
    }

    @Test void updateOfAMissingCourseRedirectsToTheListWithAnError() throws Exception {
        Mockito.when(courseService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/courses/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(courseService, Mockito.never()).save(any());
    }

    @Test void updateWithInvalidCreditsReturnsToTheEditForm() throws Exception {
        mvc.perform(post("/superadmin/courses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language")
                        .param("credits", "not-a-number"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses/1/edit"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(courseService, Mockito.never()).save(any());
    }

    @Test void updatePreservesTheServerManagedTimestamps() throws Exception {
        LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 9, 0);

        SstsCourse stored = new SstsCourse();
        stored.setId(1L);
        stored.setCode("TAM101");
        stored.setName("Introduction to Tamil");
        stored.setSubject("Tamil language");
        stored.setCreatedAt(createdAt);
        Mockito.when(courseService.findById(1L)).thenReturn(Optional.of(stored));

        mvc.perform(post("/superadmin/courses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("createdAt", "2000-01-01T00:00:00")
                        .param("code", "TAM101")
                        .param("name", "Renamed by form")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsCourse.class);
        Mockito.verify(courseService).save(captor.capture());
        assertThat(captor.getValue().getCreatedAt())
                .as("createdAt is server-managed and must survive the update")
                .isEqualTo(createdAt);
    }

    @Test void updateTurnsAnUntickIsActiveIntoFalse() throws Exception {
        // An unchecked checkbox is simply absent from the POST, so the absent
        // case is the normal "off" answer.
        mvc.perform(post("/superadmin/courses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "TAM101")
                        .param("name", "Introduction to Tamil")
                        .param("subject", "Tamil language"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"));

        var captor = ArgumentCaptor.forClass(SstsCourse.class);
        Mockito.verify(courseService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/courses/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"))
                .andExpect(flash().attributeExists("message"));
        Mockito.verify(courseService).deleteById(1L);
    }

    @Test void deleteOfAMissingCourseSaysNotFoundAndDeletesNothing() throws Exception {
        Mockito.when(courseService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/courses/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(courseService, Mockito.never()).deleteById(eq(99L));
    }

    @Test void deleteTurnsAConstraintViolationIntoAFlashError() throws Exception {
        Mockito.doThrow(new DataIntegrityViolationException("foreign key"))
                .when(courseService).deleteById(1L);

        mvc.perform(post("/superadmin/courses/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/courses"))
                .andExpect(flash().attributeExists("error"));
    }
}