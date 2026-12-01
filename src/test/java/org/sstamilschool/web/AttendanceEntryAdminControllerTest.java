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

import org.sstamilschool.controller.AttendanceEntryAdminController;
import org.sstamilschool.model.SstsAttendanceEntry;
import org.sstamilschool.model.SstsAttendanceReason;
import org.sstamilschool.model.SstsAttendanceSession;
import org.sstamilschool.model.SstsAttendanceStatus;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.service.AttendanceService;
import org.sstamilschool.service.AttendanceReasonService;
import org.sstamilschool.service.AttendanceStatusService;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.StudentService;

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

@WebMvcTest(AttendanceEntryAdminController.class)
@Import(TestSecurityConfig.class)
class AttendanceEntryAdminControllerTest {

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    @Autowired MockMvc mvc;

    @MockitoBean FeatureFlagService featureFlagService;
    @MockitoBean AttendanceService attendanceService;
    @MockitoBean StudentService studentService;
    @MockitoBean AttendanceStatusService attendanceStatusService;
    @MockitoBean AttendanceReasonService attendanceReasonService;

    private SstsStudent student;
    private SstsAttendanceSession session;
    private SstsAttendanceStatus status;
    private SstsAttendanceReason reason;
    private SstsAttendanceEntry entry;

    @BeforeEach
    void setup() {
        student = new SstsStudent();
        student.setId(7L);
        student.setFirstName("Meena");
        student.setLastName("Kumaran");

        session = new SstsAttendanceSession();
        session.setId(1L);
        session.setSessionDate(java.time.LocalDate.of(2026, 10, 3));
        session.setAttendanceMode("daily");

        status = new SstsAttendanceStatus();
        status.setId(2L);
        status.setCode("present");
        status.setLabel("Present");

        reason = new SstsAttendanceReason();
        reason.setId(3L);
        reason.setCode("illness");
        reason.setLabel("Illness");

        entry = new SstsAttendanceEntry();
        entry.setId(1L);
        entry.setSession(session);
        entry.setStudent(student);
        entry.setStatus(status);
        entry.setReason(reason);
        entry.setNotes("Flu symptoms.");
        entry.setIsExcused(true);
        entry.setParentNotified(false);
        entry.setRecordedAt(LocalDateTime.of(2026, 10, 3, 10, 30));

        Mockito.when(attendanceService.findAllEntries()).thenReturn(List.of(entry));
        Mockito.when(attendanceService.findEntryById(1L)).thenReturn(Optional.of(entry));
        Mockito.when(attendanceService.saveEntry(any())).thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(studentService.findAll()).thenReturn(List.of(student));
        Mockito.when(attendanceStatusService.findAll()).thenReturn(List.of(status));
        Mockito.when(attendanceReasonService.findAll()).thenReturn(List.of(reason));
        Mockito.when(attendanceService.findAllSessions()).thenReturn(List.of(session));
        Mockito.when(attendanceService.findSessionById(1L)).thenReturn(Optional.of(session));
        Mockito.when(studentService.findById(7L)).thenReturn(Optional.of(student));
        Mockito.when(attendanceStatusService.findById(2L)).thenReturn(Optional.of(status));
        Mockito.when(attendanceReasonService.findById(3L)).thenReturn(Optional.of(reason));
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/attendance-entries"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/attendance-entries").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-entries")                        .with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-entries/list"))
                .andExpect(content().string(containsString("Meena Kumaran")))
                .andExpect(content().string(containsString("Present")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-entries/new")                        .with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-entries/form"))
                .andExpect(content().string(containsString("New attendance entry")))
                .andExpect(content().string(containsString("Session")))
                .andExpect(content().string(containsString("Student")))
                .andExpect(content().string(containsString("Status")));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/attendance-entries")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("sessionId", "1")
                        .param("studentId", "7")
                        .param("statusId", "2")
                        .param("reasonId", "3")
                        .param("notes", "Flu symptoms.")
                        .param("isExcused", "true")
                        .param("parentNotified", "false"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries"));
        Mockito.verify(attendanceService).saveEntry(any());
    }

    @Test void createWithMissingSessionRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/attendance-entries")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "7")
                        .param("statusId", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries/new"));
        Mockito.verify(attendanceService, Mockito.never()).saveEntry(any());
    }

    @Test void createWithMissingStudentRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/attendance-entries")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("sessionId", "1")
                        .param("statusId", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries/new"));
        Mockito.verify(attendanceService, Mockito.never()).saveEntry(any());
    }

    @Test void createWithMissingStatusRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/attendance-entries")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("sessionId", "1")
                        .param("studentId", "7"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries/new"));
        Mockito.verify(attendanceService, Mockito.never()).saveEntry(any());
    }

    @Test void createWithDataIntegrityViolationShowsError() throws Exception {
        Mockito.doThrow(new DataIntegrityViolationException("uq_ssts_attendance_entries_session_student"))
                .when(attendanceService).saveEntry(any());

        mvc.perform(post("/superadmin/attendance-entries")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("sessionId", "1")
                        .param("studentId", "7")
                        .param("statusId", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries/new"));
    }

    @Test void editFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-entries/1/edit")                        .with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-entries/form"))
                .andExpect(content().string(containsString("Edit attendance entry")))
                .andExpect(content().string(containsString("Flu symptoms.")));
    }

    @Test void editMissingIdRedirectsToList() throws Exception {
        Mockito.when(attendanceService.findEntryById(99L)).thenReturn(Optional.empty());
        mvc.perform(get("/superadmin/attendance-entries/99/edit")                        .with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries"));
    }

    @Test void updateWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/attendance-entries/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("sessionId", "1")
                        .param("studentId", "7")
                        .param("statusId", "2")
                        .param("notes", "Updated notes.")
                        .param("isExcused", "true")
                        .param("parentNotified", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries"));
        Mockito.verify(attendanceService).saveEntry(any());
    }

    @Test void updateRejectsMassAssignedId() throws Exception {
        mvc.perform(post("/superadmin/attendance-entries/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "999")
                        .param("sessionId", "1")
                        .param("studentId", "7")
                        .param("statusId", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceEntry.class);
        Mockito.verify(attendanceService).saveEntry(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/attendance-entries/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries"));
        Mockito.verify(attendanceService).deleteEntryById(1L);
    }

    @Test void deleteMissingIdShowsError() throws Exception {
        Mockito.when(attendanceService.deleteEntryById(99L)).thenReturn(false);
        mvc.perform(post("/superadmin/attendance-entries/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-entries"));
        Mockito.verify(attendanceService).deleteEntryById(eq(99L));
    }
}
