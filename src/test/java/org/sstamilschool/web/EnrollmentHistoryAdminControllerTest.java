package org.sstamilschool.web;

import java.time.LocalDate;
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

import org.sstamilschool.controller.EnrollmentHistoryAdminController;
import org.sstamilschool.model.SstsEnrollmentHistory;
import org.sstamilschool.model.SstsEnrollmentReason;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.service.EnrollmentHistoryService;
import org.sstamilschool.service.EnrollmentReasonService;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.StudentService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Mirrors RoleAdminControllerTest for the /superadmin/enrollment-history module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter
 * chain is not exercised here -- @PreAuthorize on the controller still denies
 * anonymous and non-super-admin users (the saved-request redirect lives in the
 * real filter chain, verified elsewhere).
 *
 * <p>The two associations are posted as studentId/exitReasonId rather than bound
 * through the entity, so several of these tests assert that the controller
 * RESOLVES those ids to the managed SstsStudent / SstsEnrollmentReason before
 * saving -- a bound "student.id" would instead have left a detached stub whose
 * firstName is null.
 */
@WebMvcTest(EnrollmentHistoryAdminController.class)
@Import(TestSecurityConfig.class)
class EnrollmentHistoryAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean EnrollmentHistoryService enrollmentHistoryService;
    @MockitoBean StudentService studentService;
    @MockitoBean EnrollmentReasonService enrollmentReasonService;

    private SstsStudent student;
    private SstsEnrollmentReason reason;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        student = new SstsStudent();
        student.setId(7L);
        student.setFirstName("Meena");
        student.setLastName("Kumaran");
        student.setEnrollmentDate(LocalDate.of(2026, 8, 15));

        reason = new SstsEnrollmentReason();
        reason.setId(2L);
        reason.setCode("transfer_out");
        reason.setLabel("Transferred to another school");

        SstsEnrollmentHistory row = new SstsEnrollmentHistory();
        row.setId(1L);
        row.setStudent(student);
        row.setEntryDate(LocalDate.of(2026, 8, 15));
        row.setExitDate(LocalDate.of(2027, 5, 30));
        row.setExitReason(reason);
        row.setExitType("transfer");
        row.setPreviousSchool("Riverside Elementary");
        row.setNotes("Left mid-year.");

        Mockito.when(enrollmentHistoryService.findAll()).thenReturn(List.of(row));
        Mockito.when(enrollmentHistoryService.findById(1L)).thenReturn(Optional.of(row));
        Mockito.when(enrollmentHistoryService.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(studentService.findAll()).thenReturn(List.of(student));
        Mockito.when(enrollmentReasonService.findAll()).thenReturn(List.of(reason));
        Mockito.when(studentService.findById(7L)).thenReturn(Optional.of(student));
        Mockito.when(enrollmentReasonService.findById(2L)).thenReturn(Optional.of(reason));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/enrollment-history"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/enrollment-history").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/enrollment-history").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/enrollment-history/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove the row actually reached the response, not
                // just that the view name resolved.
                .andExpect(content().string(containsString("Meena")))
                .andExpect(content().string(containsString("Kumaran")))
                .andExpect(content().string(containsString("2026-08-15")))
                .andExpect(content().string(containsString("2027-05-30")))
                .andExpect(content().string(containsString("Transferred to another school")))
                .andExpect(content().string(containsString("transfer")))
                .andExpect(content().string(containsString("Riverside Elementary")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listShowsTheEmptyStateWhenThereAreNoRows() throws Exception {
        Mockito.when(enrollmentHistoryService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/enrollment-history").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No enrollment records yet")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/enrollment-history/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/enrollment-history/form"))
                .andExpect(content().string(containsString("New enrollment history")))
                // Both dropdown sources reached the form.
                .andExpect(content().string(containsString("Meena Kumaran")))
                .andExpect(content().string(containsString("Transferred to another school")))
                // The exit_type vocabulary is iterated from the controller's
                // constant, so all three values the CHECK allows are offered.
                .andExpect(content().string(containsString("withdrawal")))
                .andExpect(content().string(containsString("graduation")));
    }

    @Test void editFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/enrollment-history/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/enrollment-history/form"))
                .andExpect(content().string(containsString("Edit enrollment history")))
                .andExpect(content().string(containsString("Riverside Elementary")))
                .andExpect(content().string(containsString("Left mid-year.")));
    }

    @Test void editOfAMissingRowRedirectsToTheList() throws Exception {
        Mockito.when(enrollmentHistoryService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/enrollment-history/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history"));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-15")
                        .param("exitDate", "2027-05-30")
                        .param("exitReasonId", "2")
                        .param("exitType", "transfer")
                        .param("previousSchool", "Riverside Elementary")
                        .param("notes", "Left mid-year."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history"));

        var captor = ArgumentCaptor.forClass(SstsEnrollmentHistory.class);
        Mockito.verify(enrollmentHistoryService).save(captor.capture());
        SstsEnrollmentHistory saved = captor.getValue();
        assertThat(saved.getStudent()).isSameAs(student);
        assertThat(saved.getExitReason()).isSameAs(reason);
        assertThat(saved.getEntryDate()).isEqualTo(LocalDate.of(2026, 8, 15));
        assertThat(saved.getExitDate()).isEqualTo(LocalDate.of(2027, 5, 30));
        assertThat(saved.getExitType()).isEqualTo("transfer");
        assertThat(saved.getPreviousSchool()).isEqualTo("Riverside Elementary");
        assertThat(saved.getNotes()).isEqualTo("Left mid-year.");
    }

    @Test void createRejectsAClientSuppliedId() throws Exception {
        // The @InitBinder("history") deny-list includes "id", so a crafted id
        // cannot choose the primary key -- saving the bound object would
        // otherwise overwrite an existing row.
        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "99")
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-15"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsEnrollmentHistory.class);
        Mockito.verify(enrollmentHistoryService).save(captor.capture());
        assertThat(captor.getValue().getId()).isNull();
    }

    @Test void createWithoutAStudentRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("entryDate", "2026-08-15"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history/new"));
        Mockito.verify(enrollmentHistoryService, never()).save(any());
    }

    @Test void createWithoutAnEntryDateRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history/new"));
        Mockito.verify(enrollmentHistoryService, never()).save(any());
    }

    @Test void createRejectsAnExitDateBeforeTheEntryDate() throws Exception {
        // The same rule chk_ssts_enrollment_history_exit_dates enforces, checked
        // here so a crafted POST is a message rather than a 500.
        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-15")
                        .param("exitDate", "2026-01-01"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history/new"));
        Mockito.verify(enrollmentHistoryService, never()).save(any());
    }

    @Test void createRejectsAnExitTypeOutsideTheCheckVocabulary() throws Exception {
        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-15")
                        .param("exitType", "expelled"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history/new"));
        Mockito.verify(enrollmentHistoryService, never()).save(any());
    }

    @Test void createRejectsAnUnknownExitReason() throws Exception {
        Mockito.when(enrollmentReasonService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-15")
                        .param("exitReasonId", "99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history/new"));
        Mockito.verify(enrollmentHistoryService, never()).save(any());
    }

    @Test void createSurfacesADatabaseRejectionAsAFlashError() throws Exception {
        // student_id is NOT NULL with ON DELETE RESTRICT, so an unknown or deleted
        // student can still reach this point via a hand-run DELETE. It must be a
        // message, not a bare 500.
        Mockito.when(enrollmentHistoryService.save(any()))
                .thenThrow(new DataIntegrityViolationException("fk_violation"));

        mvc.perform(post("/superadmin/enrollment-history")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-15"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history/new"));
    }

    @Test void updateCopiesTheFormOntoTheExistingRow() throws Exception {
        mvc.perform(post("/superadmin/enrollment-history/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-20")
                        .param("exitDate", "2027-05-30")
                        .param("exitReasonId", "2")
                        .param("exitType", "withdrawal")
                        .param("previousSchool", "Riverside Elementary")
                        .param("notes", "Family moved away."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history"));

        var captor = ArgumentCaptor.forClass(SstsEnrollmentHistory.class);
        Mockito.verify(enrollmentHistoryService).save(captor.capture());
        SstsEnrollmentHistory saved = captor.getValue();
        // The row loaded by findById is updated in place, so a crafted id on the
        // POST cannot retarget the save onto another record.
        assertThat(saved.getId()).isEqualTo(1L);
        assertThat(saved.getEntryDate()).isEqualTo(LocalDate.of(2026, 8, 20));
        assertThat(saved.getExitType()).isEqualTo("withdrawal");
        assertThat(saved.getNotes()).isEqualTo("Family moved away.");
    }

    @Test void updateOfAMissingRowRedirectsToTheListWithoutSaving() throws Exception {
        Mockito.when(enrollmentHistoryService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/enrollment-history/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-15"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history"));
        Mockito.verify(enrollmentHistoryService, never()).save(any());
    }

    @Test void updateWithADroppedOptionalFieldClearsIt() throws Exception {
        // An omitted select and an emptied text field arrive as "", which is not
        // NULL -- the row must end up genuinely null, not blank text.
        mvc.perform(post("/superadmin/enrollment-history/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("entryDate", "2026-08-20")
                        .param("exitDate", "")
                        .param("exitReasonId", "")
                        .param("exitType", "")
                        .param("previousSchool", "")
                        .param("notes", ""))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsEnrollmentHistory.class);
        Mockito.verify(enrollmentHistoryService).save(captor.capture());
        SstsEnrollmentHistory saved = captor.getValue();
        assertThat(saved.getExitDate()).isNull();
        assertThat(saved.getExitReason()).isNull();
        assertThat(saved.getExitType()).isNull();
        assertThat(saved.getPreviousSchool()).isNull();
        assertThat(saved.getNotes()).isNull();
    }

    @Test void deleteRedirectsToList() throws Exception {
        Mockito.when(enrollmentHistoryService.deleteById(1L)).thenReturn(true);

        mvc.perform(post("/superadmin/enrollment-history/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history"));
        Mockito.verify(enrollmentHistoryService).deleteById(1L);
    }

    @Test void deleteOfAMissingRowStillRedirectsToList() throws Exception {
        Mockito.when(enrollmentHistoryService.deleteById(99L)).thenReturn(false);

        mvc.perform(post("/superadmin/enrollment-history/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/enrollment-history"));
        Mockito.verify(enrollmentHistoryService).deleteById(eq(99L));
    }
}