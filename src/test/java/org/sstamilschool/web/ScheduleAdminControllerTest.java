package org.sstamilschool.web;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.ScheduleAdminController;
import org.sstamilschool.model.SstsCourse;
import org.sstamilschool.model.SstsSchedule;
import org.sstamilschool.model.SstsSection;
import org.sstamilschool.model.SstsStudent;
import org.sstamilschool.service.FeatureFlagService;
import org.sstamilschool.service.ScheduleService;
import org.sstamilschool.service.SectionService;
import org.sstamilschool.service.StudentService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * @WebMvcTest slice for the schedules module.
 *
 * <p>TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter
 * chain is not exercised here -- @PreAuthorize on the controller still denies a
 * plain admin (the saved-request redirect lives in the real chain, verified
 * elsewhere).
 */
@WebMvcTest(ScheduleAdminController.class)
@Import(TestSecurityConfig.class)
class ScheduleAdminControllerTest {

    /** One &lt;option&gt;: group 1 is its attributes, group 2 its text. */
    private static final Pattern OPTION = Pattern.compile("<option\\b([^>]*)>(.*?)</option>", Pattern.DOTALL);

    @Autowired MockMvc mvc;

    @MockitoBean ScheduleService scheduleService;
    @MockitoBean StudentService studentService;
    @MockitoBean SectionService sectionService;
    /** Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice. */
    @MockitoBean FeatureFlagService featureFlagService;

    @BeforeEach
    void stubEveryModuleAsReleased() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
    }

    // ------------------------------------------------------------- fixtures

    private static SstsStudent student(long id, String first, String last) {
        SstsStudent s = new SstsStudent();
        s.setId(id);
        s.setFirstName(first);
        s.setLastName(last);
        return s;
    }

    private static SstsSection section(long id, String room, int period) {
        SstsCourse course = new SstsCourse();
        course.setId(2L);
        course.setCode("TAM101");
        course.setName("Tamil I");
        SstsSection sec = new SstsSection();
        sec.setId(id);
        sec.setCourse(course);
        sec.setRoom(room);
        sec.setPeriod(period);
        sec.setAcademicYear("2026-2027");
        sec.setTerm("Fall");
        return sec;
    }

    private static SstsSchedule row(long id, long studentId, long sectionId, String term, boolean active) {
        SstsSchedule s = new SstsSchedule();
        s.setId(id);
        s.setStudent(student(studentId, "Kavya", "Raman"));
        s.setSection(section(sectionId, "B-12", 3));
        s.setAcademicYear("2026-2027");
        s.setTerm(term);
        s.setIsActive(active);
        return s;
    }

    @BeforeEach
    void stubThePickers() {
        when(studentService.findAll()).thenReturn(List.of(
                student(4L, "Kavya", "Raman"),
                student(5L, "Arun", "Sundaram")));
        when(sectionService.findAll()).thenReturn(List.of(
                section(9L, "B-12", 3),
                section(10L, "B-14", 5)));
        // The controller re-resolves both posted ids through these services, so a
        // create/update needs them stubbed, not just the dropdown lists.
        when(studentService.findById(4L)).thenReturn(Optional.of(student(4L, "Kavya", "Raman")));
        when(sectionService.findById(9L)).thenReturn(Optional.of(section(9L, "B-12", 3)));
    }

    // ------------------------------------------------------------ authorization

    @Test
    void aPlainAdminIsRefusedTheSchedulesModule() throws Exception {
        mvc.perform(get("/superadmin/schedules").with(user("plain").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPlainAdminCannotPostIntoTheModule() throws Exception {
        mvc.perform(post("/superadmin/schedules").with(user("plain").roles("ADMIN")).with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().isForbidden());

        verify(scheduleService, never()).save(any());
    }

    // ------------------------------------------------------------------ list

    @Test
    void listRendersEveryScheduleRow() throws Exception {
        when(scheduleService.findAll()).thenReturn(List.of(
                row(1L, 4L, 9L, "Fall", true),
                row(2L, 5L, 10L, "Spring", false)));

        mvc.perform(get("/superadmin/schedules").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/schedules/list"))
                .andExpect(content().string(containsString("Kavya Raman")))
                .andExpect(content().string(containsString("Tamil I")))
                .andExpect(content().string(containsString("2026-2027")))
                .andExpect(content().string(containsString("Deactivated")))
                // The shared delete-confirm script, not a second inline copy.
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test
    void listShowsAnEmptyStateRatherThanAnEmptyTable() throws Exception {
        when(scheduleService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/schedules").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No schedules yet")));
    }

    // ------------------------------------------------------------------ form

    @Test
    void newFormOffersBothPickers() throws Exception {
        mvc.perform(get("/superadmin/schedules/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/schedules/form"))
                .andExpect(content().string(containsString("New schedule")))
                .andExpect(content().string(containsString("Kavya Raman")))
                .andExpect(content().string(containsString("Arun Sundaram")))
                .andExpect(content().string(containsString("TAM101")))
                .andExpect(content().string(containsString("B-12")))
                .andExpect(content().string(containsString("B-14")));
    }

    /**
     * Asserts that the one &lt;option&gt; whose text contains {@code label}
     * carries {@code selected="selected"}. Deliberately not a substring assertion
     * on the whole option tag: Thymeleaf emits {@code value} and {@code
     * selected} in its own attribute order and breaks the tag across lines, so a
     * literal {@code "<option selected=... value=...>"} assertion pins the
     * serialiser rather than the behaviour.
     */
    private static void assertOptionSelected(String html, String label, boolean selected) {
        Pattern OPTION = Pattern.compile("<option\\b([^>]*)>(.*?)</option>", Pattern.DOTALL);
        Matcher matcher = OPTION.matcher(html);
        boolean found = false;
        while (matcher.find()) {
            if (!matcher.group(2).contains(label)) {
                continue;
            }
            found = true;
            assertThat(matcher.group(1).contains("selected=\"selected\""))
                    .as("selected state of the option \"%s\"", label)
                    .isEqualTo(selected);
        }
        assertThat(found).as("an option whose text contains \"%s\"", label).isTrue();
    }

    @Test
    void editingAnExistingSchedulePreselectsItsStudentAndSection() throws Exception {
        when(scheduleService.findById(1L)).thenReturn(Optional.of(row(1L, 4L, 9L, "Fall", true)));

        String html = mvc.perform(get("/superadmin/schedules/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/schedules/form"))
                .andExpect(content().string(containsString("Edit schedule")))
                .andExpect(content().string(containsString("2026-2027")))
                .andReturn().getResponse().getContentAsString();

        // The STORED references are the selected options, not merely offered
        // ones -- and the options they displace are left unselected.
        assertOptionSelected(html, "Kavya Raman", true);
        assertOptionSelected(html, "Arun Sundaram", false);
        assertOptionSelected(html, "room B-12", true);
        assertOptionSelected(html, "room B-14", false);
    }

    @Test
    void editingAMissingScheduleRedirectsToTheList() throws Exception {
        when(scheduleService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/schedules/404/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules"));
    }

    /** The form model carries both picker lists on every render. */
    @Test
    void theNewFormModelCarriesBothPickerLists() throws Exception {
        mvc.perform(get("/superadmin/schedules/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("students", "sections", "schedule"));
    }

    // ---------------------------------------------------------------- create

    @Test
    void createRedirectsToTheListWithAFlash() throws Exception {
        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules"))
                .andExpect(flash().attribute("message", "Schedule created."));

        ArgumentCaptor<SstsSchedule> captor = ArgumentCaptor.forClass(SstsSchedule.class);
        verify(scheduleService).save(captor.capture());

        SstsSchedule saved = captor.getValue();
        // Re-resolved through the services, so the stored references are managed
        // rows rather than binder stubs.
        assertThat(saved.getStudent().getId()).isEqualTo(4L);
        assertThat(saved.getStudent().getLastName()).isEqualTo("Raman");
        assertThat(saved.getSection().getId()).isEqualTo(9L);
        assertThat(saved.getSection().getRoom()).isEqualTo("B-12");
        assertThat(saved.getAcademicYear()).isEqualTo("2026-2027");
        assertThat(saved.getTerm()).isEqualTo("Fall");
        assertThat(saved.isIsActive()).isTrue();
    }

    @Test
    void aMissingStudentBecomesAFlashNotA500() throws Exception {
        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules/new"))
                .andExpect(flash().attribute("error", "Student is required."));

        verify(scheduleService, never()).save(any());
    }

    @Test
    void aMissingSectionBecomesAFlashNotA500() throws Exception {
        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Section is required."));

        verify(scheduleService, never()).save(any());
    }

    /**
     * The form's pattern attribute is client-side only, so the year format is
     * re-checked server-side: the DB CHECK would otherwise turn it into a 500.
     */
    @Test
    void aMalformedAcademicYearIsRefusedBeforeTheDatabaseSeesIt() throws Exception {
        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Academic year must look like 2026-2027."));

        verify(scheduleService, never()).save(any());
    }

    @Test
    void aBlankTermIsRefused() throws Exception {
        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "   "))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Term is required."));

        verify(scheduleService, never()).save(any());
    }

    /** maxlength is client-side only, so the column limit is re-checked here. */
    @Test
    void anOverlongTermIsRefused() throws Exception {
        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "F".repeat(51)))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Term must be 50 characters or fewer."));

        verify(scheduleService, never()).save(any());
    }

    /** A posted reference id that no longer exists is a message, not a 500. */
    @Test
    void aDeletedStudentBecomesAFlashNotA500() throws Exception {
        when(studentService.findById(4L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error",
                        "That student no longer exists. Reload the page and choose another."));

        verify(scheduleService, never()).save(any());
    }

    /**
     * The unique (student, section, year, term) constraint is the database's job;
     * surface it readably instead of as a 500.
     */
    @Test
    void aConstraintViolationBecomesAFlashNotA500() throws Exception {
        doThrow(new DataIntegrityViolationException("uq_ssts_schedules_student_section_term"))
                .when(scheduleService).save(any(SstsSchedule.class));

        mvc.perform(post("/superadmin/schedules")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules/new"))
                .andExpect(flash().attributeExists("error"));
    }

    // ---------------------------------------------------------------- update

    @Test
    void updateSavesOntoTheStoredRowAndRedirects() throws Exception {
        when(scheduleService.findById(1L)).thenReturn(Optional.of(row(1L, 4L, 9L, "Fall", true)));

        mvc.perform(post("/superadmin/schedules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Spring")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules"))
                .andExpect(flash().attribute("message", "Schedule updated."));

        ArgumentCaptor<SstsSchedule> captor = ArgumentCaptor.forClass(SstsSchedule.class);
        verify(scheduleService).save(captor.capture());

        SstsSchedule saved = captor.getValue();
        assertThat(saved.getId()).as("the stored row keeps its own id").isEqualTo(1L);
        assertThat(saved.getTerm()).isEqualTo("Spring");
    }

    /**
     * An unchecked box posts the hidden false, so withdrawing an enrolment is a
     * real answer rather than a missing field -- and it must reach the row.
     */
    @Test
    void updateCanWithdrawAScheduleByUncheckingActive() throws Exception {
        when(scheduleService.findById(1L)).thenReturn(Optional.of(row(1L, 4L, 9L, "Fall", true)));

        mvc.perform(post("/superadmin/schedules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall")
                        .param("isActive", "false"))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<SstsSchedule> captor = ArgumentCaptor.forClass(SstsSchedule.class);
        verify(scheduleService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    /**
     * The @InitBinder("schedule") deny-list owns id, so a crafted id param cannot
     * retarget the write: the row saved is always the one named in the path.
     */
    @Test
    void aPostedIdCannotRetargetTheUpdateOntoAnotherRow() throws Exception {
        when(scheduleService.findById(1L)).thenReturn(Optional.of(row(1L, 4L, 9L, "Fall", true)));

        mvc.perform(post("/superadmin/schedules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "99")
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection());

        ArgumentCaptor<SstsSchedule> captor = ArgumentCaptor.forClass(SstsSchedule.class);
        verify(scheduleService).save(captor.capture());
        assertThat(captor.getValue().getId()).isEqualTo(1L);
    }

    @Test
    void updatingAMissingScheduleReportsAnErrorAndSavesNothing() throws Exception {
        when(scheduleService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/schedules/404")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026-2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules"))
                .andExpect(flash().attribute("error", "Schedule not found."));

        verify(scheduleService, never()).save(any());
    }

    @Test
    void anInvalidUpdateReturnsToTheEditForm() throws Exception {
        when(scheduleService.findById(1L)).thenReturn(Optional.of(row(1L, 4L, 9L, "Fall", true)));

        mvc.perform(post("/superadmin/schedules/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("studentId", "4")
                        .param("sectionId", "9")
                        .param("academicYear", "2026/2027")
                        .param("term", "Fall"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules/1/edit"))
                .andExpect(flash().attribute("error", "Academic year must look like 2026-2027."));

        verify(scheduleService, never()).save(any());
    }

    // ---------------------------------------------------------------- delete

    @Test
    void deleteRemovesTheRow() throws Exception {
        when(scheduleService.findById(1L)).thenReturn(Optional.of(row(1L, 4L, 9L, "Fall", true)));

        mvc.perform(post("/superadmin/schedules/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/schedules"))
                .andExpect(flash().attribute("message", "Schedule deleted."));

        verify(scheduleService).deleteById(1L);
    }

    @Test
    void deletingAMissingRowReportsAnErrorAndDeletesNothing() throws Exception {
        when(scheduleService.findById(404L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/schedules/404/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("error", "Schedule not found."));

        verify(scheduleService, never()).deleteById(any());
    }

    /** Something still referencing the row is a message, not a 500. */
    @Test
    void aReferencedScheduleIsRefusedWithAMessage() throws Exception {
        when(scheduleService.findById(1L)).thenReturn(Optional.of(row(1L, 4L, 9L, "Fall", true)));
        doThrow(new DataIntegrityViolationException("fk violation"))
                .when(scheduleService).deleteById(1L);

        mvc.perform(post("/superadmin/schedules/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
    }

    // ----------------------------------------------------------- the form model

    /** button--ghost has no CSS rule anywhere, so only markup catches it. */
    @Test
    void cancelLinkUsesTheSameSecondaryClassAsEveryOtherAdminForm() throws Exception {
        String html = mvc.perform(get("/superadmin/schedules/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("class=\"button secondary\"")
                .doesNotContain("button--ghost");
    }
}