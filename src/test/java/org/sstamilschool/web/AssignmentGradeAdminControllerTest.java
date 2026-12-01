package org.sstamilschool.web;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import org.sstamilschool.controller.AssignmentGradeAdminController;
import org.sstamilschool.model.SstsAssignment;
import org.sstamilschool.model.SstsAssignmentGrade;
import org.sstamilschool.model.SstsRole;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.model.SstsUser;
import org.sstamilschool.service.AssignmentGradeService;
import org.sstamilschool.service.AssignmentService;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.StudentService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AssignmentGradeAdminController.class)
@Import(TestSecurityConfig.class)
class AssignmentGradeAdminControllerTest {

    @Autowired MockMvc mvc;

    @MockitoBean AssignmentGradeService assignmentGradeService;
    @MockitoBean StudentService studentService;
    @MockitoBean AssignmentService assignmentService;
    @MockitoBean FeatureFlagService featureFlagService;

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    private static SstsUser admin(String username) {
        SstsRole role = new SstsRole();
        role.setName("super_admin");
        SstsUser u = new SstsUser();
        u.setId(1L);
        u.setUsername(username);
        u.setFullName("Test Admin");
        u.setUserType("admin");
        u.setRole(role);
        return u;
    }

    private static RequestPostProcessor asSuperAdmin() {
        return user(admin("ssts_admin"));
    }

    private static SstsStudent student(long id, String first, String last) {
        SstsStudent s = new SstsStudent();
        s.setId(id);
        s.setFirstName(first);
        s.setLastName(last);
        return s;
    }

    private static SstsAssignment assignment(long id, String title) {
        SstsAssignment a = new SstsAssignment();
        a.setId(id);
        a.setTitle(title);
        return a;
    }

    private static SstsAssignmentGrade row(long id, long studentId, String studentFirst, String studentLast,
                                          long assignmentId, String assignmentTitle,
                                          String points, String comments, boolean locked) {
        SstsAssignmentGrade g = new SstsAssignmentGrade();
        g.setId(id);
        SstsStudent s = student(studentId, studentFirst, studentLast);
        g.setStudent(s);
        SstsAssignment a = assignment(assignmentId, assignmentTitle);
        g.setAssignment(a);
        if (points != null && !points.isEmpty()) {
            g.setPoints(new BigDecimal(points));
        }
        g.setComments(comments);
        g.setIsLocked(locked);
        g.setSubmittedAt(LocalDateTime.parse("2026-02-13T10:30:00"));
        g.setModifiedAt(LocalDateTime.parse("2026-02-14T11:00:00"));
        return g;
    }

    @BeforeEach
    void stubThePickers() {
        when(studentService.findAll()).thenReturn(List.of(
                student(4L, "Kavya", "Raman"),
                student(5L, "Arun", "Sundaram")));
        when(assignmentService.findAll()).thenReturn(List.of(
                assignment(1L, "Unit 2 Essay"),
                assignment(2L, "Final Project")));
    }

    @Test
    void listRendersEveryGradeRow() throws Exception {
        when(assignmentGradeService.findAll()).thenReturn(List.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false),
                row(2L, 5L, "Arun", "Sundaram", 2L, "Final Project", "88.00", null, true)));

        mvc.perform(get("/superadmin/assignment-grades").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignment-grades/list"))
                .andExpect(content().string(containsString("Kavya Raman")))
                .andExpect(content().string(containsString("Unit 2 Essay")))
                .andExpect(content().string(containsString("45.50")))
                .andExpect(content().string(containsString("Final Project")))
                .andExpect(content().string(containsString("88.00")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test
    void listShowsAnEmptyStateRatherThanAnEmptyTable() throws Exception {
        when(assignmentGradeService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/assignment-grades").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No assignment grades yet")));
    }

    @Test
    void newFormOffersBothPickers() throws Exception {
        mvc.perform(get("/superadmin/assignment-grades/new").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignment-grades/form"))
                .andExpect(content().string(containsString("New assignment grade")))
                .andExpect(content().string(containsString("Kavya Raman")))
                .andExpect(content().string(containsString("Arun Sundaram")))
                .andExpect(content().string(containsString("Unit 2 Essay")))
                .andExpect(content().string(containsString("Final Project")));
    }

    @Test
    void debugPrintEditFormHtml() throws Exception {
        when(assignmentGradeService.findById(1L)).thenReturn(Optional.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false)));

        String html = mvc.perform(get("/superadmin/assignment-grades/1/edit").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        java.util.regex.Pattern p = java.util.regex.Pattern.compile("<select[^>]*>.*?</select>", java.util.regex.Pattern.DOTALL);
        java.util.regex.Matcher m = p.matcher(html);
        while (m.find()) {
            System.out.println("SELECT BLOCK: " + m.group());
        }
    }

    @Test
    void editFormPreselectsItsStudentAndAssignment() throws Exception {
        when(assignmentGradeService.findById(1L)).thenReturn(Optional.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false)));

        mvc.perform(get("/superadmin/assignment-grades/1/edit").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/assignment-grades/form"))
                .andExpect(content().string(containsString("Edit assignment grade")))
                .andExpect(content().string(containsString("Good work")))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s).*value=\"4\".*selected=\"selected\".*Kavya Raman.*")))
                .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s).*value=\"1\".*selected=\"selected\".*Unit 2 Essay.*")));
    }

    @Test
    void editingAMissingGradeRedirectsToList() throws Exception {
        when(assignmentGradeService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/assignment-grades/404/edit").with(asSuperAdmin()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"));
    }

    @Test
    void cancelLinkUsesTheSameSecondaryClassAsEveryOtherAdminForm() throws Exception {
        String html = mvc.perform(get("/superadmin/assignment-grades/new").with(asSuperAdmin()))
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("class=\"button secondary\"")
                .doesNotContain("button--ghost");
    }

    @Test
    void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/assignment-grades").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", "45.50")
                        .param("comments", "Nice job")
                        .param("isLocked", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"))
                .andExpect(flash().attribute("message", "Assignment grade created."));

        ArgumentCaptor<SstsAssignmentGrade> captor = ArgumentCaptor.forClass(SstsAssignmentGrade.class);
        verify(assignmentGradeService).save(captor.capture());

        SstsAssignmentGrade saved = captor.getValue();
        assertThat(saved.getStudent().getId()).isEqualTo(4L);
        assertThat(saved.getAssignment().getId()).isEqualTo(1L);
        assertThat(saved.getPoints()).isEqualByComparingTo(new BigDecimal("45.50"));
        assertThat(saved.getComments()).isEqualTo("Nice job");
        assertThat(saved.isIsLocked()).isTrue();
    }

    @Test
    void createRejectsMissingStudent() throws Exception {
        mvc.perform(post("/superadmin/assignment-grades").with(asSuperAdmin()).with(csrf())
                        .param("assignment.id", "1")
                        .param("points", "45.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades/new"))
                .andExpect(flash().attribute("error", "Choose a student."));

        verify(assignmentGradeService, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void createRejectsMissingAssignment() throws Exception {
        mvc.perform(post("/superadmin/assignment-grades").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("points", "45.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades/new"))
                .andExpect(flash().attribute("error", "Choose an assignment."));

        verify(assignmentGradeService, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void createRejectsMissingPoints() throws Exception {
        mvc.perform(post("/superadmin/assignment-grades").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades/new"))
                .andExpect(flash().attribute("error", "Enter the points earned."));

        verify(assignmentGradeService, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void createTranslatesAConstraintViolationIntoAFlashError() throws Exception {
        doThrow(new DataIntegrityViolationException("fk violation"))
                .when(assignmentGradeService).save(any(SstsAssignmentGrade.class));

        mvc.perform(post("/superadmin/assignment-grades").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", "45.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades/new"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    void createStoresAnUntickedLockedBoxAsFalse() throws Exception {
        mvc.perform(post("/superadmin/assignment-grades").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", "45.50")
                        .param("isLocked", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"));

        ArgumentCaptor<SstsAssignmentGrade> captor = ArgumentCaptor.forClass(SstsAssignmentGrade.class);
        verify(assignmentGradeService).save(captor.capture());
        assertThat(captor.getValue().isIsLocked())
                .as("an unticked Locked box must store false, not the entity's true default")
                .isFalse();
    }

    @Test
    void createStoresATickedLockedBoxAsTrue() throws Exception {
        mvc.perform(post("/superadmin/assignment-grades").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", "45.50")
                        .param("isLocked", "true")
                        .param("isLocked", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"));

        ArgumentCaptor<SstsAssignmentGrade> captor = ArgumentCaptor.forClass(SstsAssignmentGrade.class);
        verify(assignmentGradeService).save(captor.capture());
        assertThat(captor.getValue().isIsLocked())
                .as("the checkbox value must win over the hidden companion when ticked")
                .isTrue();
    }

    @Test
    void updateWritesOntoTheStoredRowAndKeepsItsId() throws Exception {
        when(assignmentGradeService.findById(1L)).thenReturn(Optional.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false)));

        mvc.perform(post("/superadmin/assignment-grades/1").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "5")
                        .param("assignment.id", "2")
                        .param("points", "92.75")
                        .param("comments", "Excellent")
                        .param("isLocked", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"))
                .andExpect(flash().attribute("message", "Assignment grade updated."));

        ArgumentCaptor<SstsAssignmentGrade> captor = ArgumentCaptor.forClass(SstsAssignmentGrade.class);
        verify(assignmentGradeService).save(captor.capture());

        SstsAssignmentGrade saved = captor.getValue();
        assertThat(saved.getId())
                .as("the id must come from the path variable, never from the request body")
                .isEqualTo(1L);
        assertThat(saved.getStudent().getId()).isEqualTo(5L);
        assertThat(saved.getAssignment().getId()).isEqualTo(2L);
        assertThat(saved.getPoints()).isEqualByComparingTo(new BigDecimal("92.75"));
        assertThat(saved.getComments()).isEqualTo("Excellent");
        assertThat(saved.isIsLocked()).isTrue();
    }

    @Test
    void updateRejectsAClientSuppliedId() throws Exception {
        when(assignmentGradeService.findById(1L)).thenReturn(Optional.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false)));

        mvc.perform(post("/superadmin/assignment-grades/1").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", "47.25")
                        .param("id", "99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"));

        ArgumentCaptor<SstsAssignmentGrade> captor = ArgumentCaptor.forClass(SstsAssignmentGrade.class);
        verify(assignmentGradeService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test
    void updateOfAnUnknownIdRedirectsToList() throws Exception {
        when(assignmentGradeService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/assignment-grades/99").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", "47.25"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"))
                .andExpect(flash().attribute("error", "That assignment grade no longer exists."));

        verify(assignmentGradeService, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void updateWithInvalidFieldsReturnsToTheForm() throws Exception {
        when(assignmentGradeService.findById(1L)).thenReturn(Optional.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false)));

        mvc.perform(post("/superadmin/assignment-grades/1").with(asSuperAdmin()).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades/1/edit"))
                .andExpect(flash().attribute("error", "Enter the points earned."));

        verify(assignmentGradeService, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void deleteRedirectsToList() throws Exception {
        when(assignmentGradeService.findById(1L)).thenReturn(Optional.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false)));

        mvc.perform(post("/superadmin/assignment-grades/1/delete").with(asSuperAdmin()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"))
                .andExpect(flash().attribute("message", "Assignment grade deleted."));

        verify(assignmentGradeService).deleteById(1L);
    }

    @Test
    void deleteOfAnUnknownIdReportsNotFoundAndDeletesNothing() throws Exception {
        when(assignmentGradeService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/assignment-grades/404/delete").with(asSuperAdmin()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"))
                .andExpect(flash().attribute("error", "That assignment grade no longer exists."));

        verify(assignmentGradeService, org.mockito.Mockito.never()).deleteById(any());
    }

    @Test
    void deleteTranslatesAConstraintViolationIntoAFlashError() throws Exception {
        when(assignmentGradeService.findById(1L)).thenReturn(Optional.of(
                row(1L, 4L, "Kavya", "Raman", 1L, "Unit 2 Essay", "45.50", "Good work", false)));
        doThrow(new DataIntegrityViolationException("fk violation"))
                .when(assignmentGradeService).deleteById(1L);

        mvc.perform(post("/superadmin/assignment-grades/1/delete").with(asSuperAdmin()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/assignment-grades"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    void theNewFormModelCarriesBothPickerLists() throws Exception {
        mvc.perform(get("/superadmin/assignment-grades/new").with(asSuperAdmin()))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("students", "assignments", "grade"));
    }

    @Test
    void aPlainAdminIsRefusedTheAssignmentGradesModule() throws Exception {
        mvc.perform(get("/superadmin/assignment-grades").with(user("plain").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPlainAdminCannotPostIntoTheModule() throws Exception {
        mvc.perform(post("/superadmin/assignment-grades").with(user("plain").roles("ADMIN")).with(csrf())
                        .param("student.id", "4")
                        .param("assignment.id", "1")
                        .param("points", "45.50"))
                .andExpect(status().isForbidden());

        verify(assignmentGradeService, org.mockito.Mockito.never()).save(any());
    }
}
