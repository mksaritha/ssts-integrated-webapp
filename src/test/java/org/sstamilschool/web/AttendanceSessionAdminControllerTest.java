package org.sstamilschool.web;

import java.time.LocalDate;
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

import org.sstamilschool.controller.AttendanceSessionAdminController;
import org.sstamilschool.model.SstsAttendanceSession;
import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.service.AttendanceService;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.SectionService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
 * @WebMvcTest slice for the /superadmin/attendance-sessions module, mirroring
 * RoleAdminControllerTest. TestSecurityConfig permitAll's every URL, so the real
 * SecurityConfig filter chain is not exercised here -- @PreAuthorize on the
 * controller still denies anonymous and non-super-admin users (the saved-request
 * redirect lives in the real filter chain, verified elsewhere).
 *
 * <p>The mass-assignment cases are the reason this class has opinions: the form
 * object is the bound entity, so the tests pin that a crafted {@code section.id}
 * cannot retarget the reference and that an unknown mode is a flash rather than
 * a 500, both of which are invisible to a status-code assertion.
 */
@WebMvcTest(AttendanceSessionAdminController.class)
@Import(TestSecurityConfig.class)
class AttendanceSessionAdminControllerTest {

    private static final RequestPostProcessor SUPER_ADMIN = user("ssts_admin").roles("SUPER_ADMIN");

    @Autowired MockMvc mvc;

    @MockitoBean AttendanceService attendanceService;
    @MockitoBean SectionService sectionService;
    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    private static SstsSection section(long id, String room, String courseName) {
        SstsCourse course = new SstsCourse();
        course.setId(id);
        course.setName(courseName);
        SstsSection s = new SstsSection();
        s.setId(id);
        s.setRoom(room);
        s.setCourse(course);
        s.setPeriod(1);
        s.setAcademicYear("2026-2027");
        s.setTerm("Fall");
        return s;
    }

    private static SstsAttendanceSession stored(Long id, String date, String mode) {
        SstsAttendanceSession s = new SstsAttendanceSession();
        s.setId(id);
        s.setSection(section(1L, "Room 101", "Tamil Level 1"));
        s.setSessionDate(LocalDate.parse(date));
        s.setAttendanceMode(mode);
        s.setIsActive(true);
        return s;
    }

    private static SstsAttendanceSession deactivated(Long id, String date, String mode, int period) {
        SstsAttendanceSession s = stored(id, date, mode);
        s.setPeriod(period);
        s.setIsActive(false);
        return s;
    }

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
        when(sectionService.findAll()).thenReturn(List.of(
                section(1L, "Room 101", "Tamil Level 1"),
                section(2L, "Room 102", "Tamil Level 2")));
        when(attendanceService.findAllSessions()).thenReturn(List.of(
                stored(1L, "2026-10-01", "daily"),
                deactivated(2L, "2026-10-02", "by_period", 4)));
    }

    // -------------------------------------------------------- authorization

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/attendance-sessions"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/attendance-sessions").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void aPlainAdminIsRefused() throws Exception {
        mvc.perform(get("/superadmin/attendance-sessions").with(user("plain").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- list

    @Test void listRendersEveryColumnAndTheSharedDeleteScript() throws Exception {
        mvc.perform(get("/superadmin/attendance-sessions").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-sessions/list"))
                // @WebMvcTest renders the real Thymeleaf template, so content
                // assertions prove the joined section actually reached the page.
                .andExpect(content().string(containsString("Room 101")))
                .andExpect(content().string(containsString("Tamil Level 1")))
                .andExpect(content().string(containsString("2026-10-01")))
                .andExpect(content().string(containsString("by_period")))
                .andExpect(content().string(containsString("Active")))
                .andExpect(content().string(containsString("Deactivated")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void listRendersTheEmptyStateWhenThereAreNoSessions() throws Exception {
        when(attendanceService.findAllSessions()).thenReturn(List.of());

        mvc.perform(get("/superadmin/attendance-sessions").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No attendance sessions yet")));
    }

    // ---------------------------------------------------------------- form

    @Test void newFormRendersTheSectionPickerAndEveryMode() throws Exception {
        mvc.perform(get("/superadmin/attendance-sessions/new").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-sessions/form"))
                .andExpect(content().string(containsString("New attendance session")))
                .andExpect(content().string(containsString("Room 101")))
                .andExpect(content().string(containsString("Tamil Level 2")))
                // The mode vocabulary is read from the controller's list, so the
                // markup cannot offer a value the controller would refuse.
                .andExpect(content().string(containsString("daily")))
                .andExpect(content().string(containsString("weekly")))
                .andExpect(content().string(containsString("by_period")));
    }

    @Test void editFormRendersTheStoredSessionWithItsSectionAndModeSelected() throws Exception {
        when(attendanceService.findSessionById(1L)).thenReturn(Optional.of(stored(1L, "2026-10-01", "weekly")));

        String html = mvc.perform(get("/superadmin/attendance-sessions/1/edit").with(SUPER_ADMIN))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-sessions/form"))
                .andExpect(content().string(containsString("Edit attendance session")))
                .andExpect(content().string(containsString("2026-10-01")))
                // And the form must post to the row, not to the collection.
                .andExpect(content().string(containsString("action=\"/superadmin/attendance-sessions/1\"")))
                .andReturn().getResponse().getContentAsString();

        // The heading alone would not prove it: this form once rendered as the
        // NEW one, because ${session} resolved to null (see
        // AttendanceSessionAdminController.FORM_ATTRIBUTE). Pin the two
        // preselected controls too, so the stored row is visibly the one being
        // edited. AssertJ rather than Hamcrest because these are "contains"
        // regexes, not full-string matches. (?s) because Prettier wraps these
        // attributes onto separate lines.
        assertThat(html).containsPattern("(?s)<option\\s+value=\"1\"\\s+selected=\"selected\"");
        assertThat(html).containsPattern("(?s)<option\\s+value=\"weekly\"\\s+selected=\"selected\"");
    }

    @Test void editingAMissingSessionRedirectsToTheList() throws Exception {
        when(attendanceService.findSessionById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/attendance-sessions/404/edit").with(SUPER_ADMIN))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions"));
    }

    // -------------------------------------------------------------- create

    @Test void createResolvesTheSectionFromThePostedIdAndSaves() throws Exception {
        when(sectionService.findById(2L)).thenReturn(Optional.of(section(2L, "Room 102", "Tamil Level 2")));

        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "2")
                        .param("sessionDate", "2026-10-05")
                        .param("period", "3")
                        .param("attendanceMode", "by_period")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions"))
                .andExpect(flash().attributeExists("message"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceSession.class);
        verify(attendanceService).saveSession(captor.capture());
        SstsAttendanceSession saved = captor.getValue();
        assertThat(saved.getSection().getId()).isEqualTo(2L);
        assertThat(saved.getSessionDate()).isEqualTo(LocalDate.parse("2026-10-05"));
        assertThat(saved.getPeriod()).isEqualTo(3);
        assertThat(saved.getAttendanceMode()).isEqualTo("by_period");
        assertThat(saved.isIsActive()).isTrue();
    }

    /**
     * The section is posted as a plain id and re-resolved through SectionService,
     * and {@code section} is on the binder deny-list. Together those mean a
     * crafted {@code section.id} cannot retarget the stored reference -- only
     * sectionId counts.
     */
    @Test void aCraftedSectionIdOnTheEntityCannotRetargetTheSave() throws Exception {
        when(sectionService.findById(1L)).thenReturn(Optional.of(section(1L, "Room 101", "Tamil Level 1")));

        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1")
                        .param("section.id", "2")
                        .param("sessionDate", "2026-10-05"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsAttendanceSession.class);
        verify(attendanceService).saveSession(captor.capture());
        assertThat(captor.getValue().getSection().getId())
                .as("the resolved sectionId must win over a crafted section.id")
                .isEqualTo(1L);
    }

    @Test void createWithNoDateRedirectsWithAnErrorAndSavesNothing() throws Exception {
        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions/new"))
                .andExpect(flash().attributeExists("error"));

        verify(attendanceService, never()).saveSession(any());
    }

    @Test void createWithAMissingSectionRedirectsWithAnErrorAndSavesNothing() throws Exception {
        // A missing sectionId resolves to nothing, so nothing is written.
        when(sectionService.findById(999L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "999")
                        .param("sessionDate", "2026-10-05"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions/new"))
                .andExpect(flash().attributeExists("error"));

        verify(attendanceService, never()).saveSession(any());
    }

    @Test void createWithAnUnknownModeRedirectsWithAnErrorAndSavesNothing() throws Exception {
        // A <select> offering three values is not a whitelist: a crafted POST can
        // send anything, and chk_ssts_attendance_sessions_mode would 500 on it.
        when(sectionService.findById(1L)).thenReturn(Optional.of(section(1L, "Room 101", "Tamil Level 1")));

        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1")
                        .param("sessionDate", "2026-10-05")
                        .param("attendanceMode", "hourly"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions/new"))
                .andExpect(flash().attribute("error",
                        "Attendance mode must be one of: daily, weekly, by_period."));

        verify(attendanceService, never()).saveSession(any());
    }

    @Test void createWithPeriodBelowOneRedirectsWithAnErrorAndSavesNothing() throws Exception {
        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1")
                        .param("sessionDate", "2026-10-05")
                        .param("period", "0"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions/new"))
                .andExpect(flash().attribute("error", "Period must be at least 1."));

        verify(attendanceService, never()).saveSession(any());
    }

    /**
     * The UNIQUE on (section_id, session_date, period) is the real guarantee and
     * cannot be pre-checked here, so it has to surface as a flash, not a 500.
     */
    @Test void aDuplicateSessionBecomesAFlashNotA500() throws Exception {
        when(sectionService.findById(1L)).thenReturn(Optional.of(section(1L, "Room 101", "Tamil Level 1")));
        doThrow(new DataIntegrityViolationException("uq_ssts_attendance_sessions_section_date_period"))
                .when(attendanceService).saveSession(any());

        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1")
                        .param("sessionDate", "2026-10-05"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions/new"))
                .andExpect(flash().attributeExists("error"));
    }

    /** A blank period is valid (a whole-day session), and the mode falls back to the default. */
    @Test void createWithoutAPeriodKeepsItNullAndDefaultsTheMode() throws Exception {
        when(sectionService.findById(1L)).thenReturn(Optional.of(section(1L, "Room 101", "Tamil Level 1")));

        mvc.perform(post("/superadmin/attendance-sessions").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1")
                        .param("sessionDate", "2026-10-05")
                        .param("attendanceMode", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceSession.class);
        verify(attendanceService).saveSession(captor.capture());
        assertThat(captor.getValue().getPeriod()).isNull();
        assertThat(captor.getValue().getAttendanceMode()).isEqualTo("daily");
    }

    // -------------------------------------------------------------- update

    @Test void updateCopiesOntoTheStoredRowAndRedirects() throws Exception {
        SstsAttendanceSession existing = stored(1L, "2026-10-01", "daily");
        when(attendanceService.findSessionById(1L)).thenReturn(Optional.of(existing));
        when(sectionService.findById(2L)).thenReturn(Optional.of(section(2L, "Room 102", "Tamil Level 2")));

        mvc.perform(post("/superadmin/attendance-sessions/1").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "2")
                        .param("sessionDate", "2026-10-09")
                        .param("period", "4")
                        .param("attendanceMode", "weekly"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions"))
                .andExpect(flash().attributeExists("message"));

        // The STORED row is saved, not the bound form object, so a crafted id
        // cannot retarget the update onto another row.
        verify(attendanceService).saveSession(existing);
        assertThat(existing.getSection().getId()).isEqualTo(2L);
        assertThat(existing.getSessionDate()).isEqualTo(LocalDate.parse("2026-10-09"));
        assertThat(existing.getPeriod()).isEqualTo(4);
        assertThat(existing.getAttendanceMode()).isEqualTo("weekly");
    }

    @Test void updateOfAMissingSessionReportsAnErrorAndSavesNothing() throws Exception {
        when(attendanceService.findSessionById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/attendance-sessions/404").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1")
                        .param("sessionDate", "2026-10-09"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions"))
                .andExpect(flash().attributeExists("error"));

        verify(attendanceService, never()).saveSession(any());
    }

    @Test void aFailedUpdateReturnsToTheEditForm() throws Exception {
        when(attendanceService.findSessionById(1L)).thenReturn(Optional.of(stored(1L, "2026-10-01", "daily")));
        when(sectionService.findById(1L)).thenReturn(Optional.of(section(1L, "Room 101", "Tamil Level 1")));
        doThrow(new DataIntegrityViolationException("uq_ssts_attendance_sessions_section_date_period"))
                .when(attendanceService).saveSession(any());

        mvc.perform(post("/superadmin/attendance-sessions/1").with(SUPER_ADMIN).with(csrf())
                        .param("sectionId", "1")
                        .param("sessionDate", "2026-10-09"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions/1/edit"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void updateWithAnUnknownModeReturnsToTheEditForm() throws Exception {
        when(attendanceService.findSessionById(1L)).thenReturn(Optional.of(stored(1L, "2026-10-01", "daily")));

        mvc.perform(post("/superadmin/attendance-sessions/1").with(SUPER_ADMIN).with(csrf())
                        .param("sessionDate", "2026-10-09")
                        .param("attendanceMode", "hourly"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions/1/edit"))
                .andExpect(flash().attributeExists("error"));

        verify(attendanceService, never()).saveSession(any());
    }

    // -------------------------------------------------------------- delete

    @Test void deleteRedirectsToTheListWithAConfirmation() throws Exception {
        when(attendanceService.deleteSessionById(1L)).thenReturn(true);

        mvc.perform(post("/superadmin/attendance-sessions/1/delete").with(SUPER_ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions"))
                .andExpect(flash().attributeExists("message"));

        verify(attendanceService).deleteSessionById(1L);
    }

    @Test void deletingAMissingSessionReportsAnError() throws Exception {
        when(attendanceService.deleteSessionById(404L)).thenReturn(false);

        mvc.perform(post("/superadmin/attendance-sessions/404/delete").with(SUPER_ADMIN).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-sessions"))
                .andExpect(flash().attribute("error", "Attendance session not found."));
    }

    @Test void deleteRequiresCsrf() throws Exception {
        mvc.perform(post("/superadmin/attendance-sessions/1/delete").with(SUPER_ADMIN))
                .andExpect(status().isForbidden());
        verify(attendanceService, never()).deleteSessionById(eq(1L));
    }
}