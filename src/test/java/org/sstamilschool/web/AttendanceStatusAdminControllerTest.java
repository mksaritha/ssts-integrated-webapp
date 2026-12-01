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

import org.sstamilschool.controller.AttendanceStatusAdminController;
import org.sstamilschool.model.SstsAttendanceStatus;
import org.sstamilschool.service.AttendanceStatusService;
import org.sstamilschool.service.FeatureFlagService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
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
 * Mirrors RoleAdminControllerTest for the /superadmin/attendance-statuses module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter
 * chain is not exercised here -- @PreAuthorize on the controller still denies
 * anonymous and non-super-admin users (the saved-request redirect lives in the
 * real filter chain, verified elsewhere).
 *
 * <p>@WebMvcTest renders the real Thymeleaf template, so the content assertions
 * prove the bound status reached the page (the isExcused / isActive checkbox
 * fields resolve against the entity) and not merely that the view name did.
 */
@WebMvcTest(AttendanceStatusAdminController.class)
@Import(TestSecurityConfig.class)
class AttendanceStatusAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean AttendanceStatusService attendanceStatusService;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);

        Mockito.when(attendanceStatusService.findAll())
                .thenReturn(List.of(attendanceStatus(1L, "present", "Present", 0, false, true)));
        Mockito.when(attendanceStatusService.findById(1L))
                .thenReturn(Optional.of(attendanceStatus(1L, "present", "Present", 0, false, true)));
        Mockito.when(attendanceStatusService.deleteById(1L)).thenReturn(true);
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/attendance-statuses"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/attendance-statuses").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-statuses").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-statuses/list"))
                .andExpect(content().string(containsString("Attendance Statuses")))
                .andExpect(content().string(containsString("present")))
                .andExpect(content().string(containsString("Present")))
                .andExpect(content().string(containsString("Sort Order")))
                // The shared delete-confirm script is included, not re-inlined.
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-statuses/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-statuses/form"))
                .andExpect(content().string(containsString("New attendance status")))
                .andExpect(content().string(containsString("name=\"code\"")))
                .andExpect(content().string(containsString("name=\"label\"")))
                .andExpect(content().string(containsString("name=\"sortOrder\"")))
                // th:field="*{isActive}" against the entity's isIsActive() getter
                // must resolve, or the whole form fails to render.
                .andExpect(content().string(containsString("name=\"isExcused\"")))
                .andExpect(content().string(containsString("name=\"isActive\"")));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "absent_excused")
                        .param("label", "Absent - excused")
                        .param("sortOrder", "3")
                        .param("isExcused", "true")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"))
                .andExpect(flash().attributeExists("message"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceStatus.class);
        Mockito.verify(attendanceStatusService).save(captor.capture());
        SstsAttendanceStatus saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("absent_excused");
        assertThat(saved.getLabel()).isEqualTo("Absent - excused");
        assertThat(saved.getSortOrder()).isEqualTo(3);
        assertThat(saved.isIsExcused()).isTrue();
        assertThat(saved.isIsActive()).isTrue();
    }

    @Test void createTrimsCodeAndLabelAndDefaultsABlankSortOrder() throws Exception {
        // A blank number input posts "", which binds to a null Integer and would
        // violate the NOT NULL sort_order column.
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "  absent_unexcused  ")
                        .param("label", "  Absent - unexcused  ")
                        .param("sortOrder", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceStatus.class);
        Mockito.verify(attendanceStatusService).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("absent_unexcused");
        assertThat(captor.getValue().getLabel()).isEqualTo("Absent - unexcused");
        assertThat(captor.getValue().getSortOrder()).isZero();
    }

    @Test void createRejectsAClientSuppliedId() throws Exception {
        // @InitBinder("status") denies id, so a crafted id on create cannot write
        // one status's data over another's row.
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "42")
                        .param("code", "present")
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsAttendanceStatus.class);
        Mockito.verify(attendanceStatusService).save(captor.capture());
        assertThat(captor.getValue().getId()).as("id must not be mass-assignable").isNull();
    }

    @Test void createRejectsAClientSuppliedTimestamp() throws Exception {
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "present")
                        .param("label", "Present")
                        .param("createdAt", "2001-01-01T00:00:00")
                        .param("updatedAt", "2001-01-01T00:00:00"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsAttendanceStatus.class);
        Mockito.verify(attendanceStatusService).save(captor.capture());
        assertThat(captor.getValue().getCreatedAt()).as("createdAt is server-managed").isNull();
        assertThat(captor.getValue().getUpdatedAt()).as("updatedAt is server-managed").isNull();
    }

    @Test void createWithBlankCodeRedirectsWithErrorAndNeverSaves() throws Exception {
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses/new"))
                .andExpect(flash().attribute("error", "Code is required."));
        Mockito.verify(attendanceStatusService, Mockito.never()).save(any());
    }

    @Test void createWithBlankLabelRedirectsWithError() throws Exception {
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses/new"))
                .andExpect(flash().attribute("error", "Label is required."));
        Mockito.verify(attendanceStatusService, Mockito.never()).save(any());
    }

    @Test void createRejectsAnOverlongCodeAndLabel() throws Exception {
        // maxlength is client-side only; the controller re-checks the column
        // limits, or an over-length value becomes a bare 500.
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "c".repeat(51))
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses/new"))
                .andExpect(flash().attribute("error", "Code must be at most 50 characters."));
        Mockito.verify(attendanceStatusService, Mockito.never()).save(any());
    }

    @Test void createRejectsANegativeSortOrder() throws Exception {
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "present")
                        .param("label", "Present")
                        .param("sortOrder", "-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses/new"))
                .andExpect(flash().attribute("error", "Sort order must be zero or greater."));
        Mockito.verify(attendanceStatusService, Mockito.never()).save(any());
    }

    @Test void createTranslatesTheUniqueCodeRaceIntoAFlashError() throws Exception {
        Mockito.when(attendanceStatusService.save(any()))
                .thenThrow(new DataIntegrityViolationException("uq_ssts_attendance_statuses_code"));
        mvc.perform(post("/superadmin/attendance-statuses")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "present")
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses/new"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void editFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-statuses/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-statuses/form"))
                .andExpect(content().string(containsString("Edit attendance status")))
                .andExpect(content().string(containsString("value=\"present\"")))
                .andExpect(content().string(containsString("value=\"Present\"")));
    }

    @Test void editOfAMissingRowRedirectsToTheList() throws Exception {
        Mockito.when(attendanceStatusService.findById(99L)).thenReturn(Optional.empty());
        mvc.perform(get("/superadmin/attendance-statuses/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void updateRedirectsToListAndCopiesOntoTheLoadedRow() throws Exception {
        SstsAttendanceStatus existing = attendanceStatus(1L, "present", "Present", 0, false, true);
        Mockito.when(attendanceStatusService.findById(1L)).thenReturn(Optional.of(existing));

        mvc.perform(post("/superadmin/attendance-statuses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "present_active")
                        .param("label", "Present (in class)")
                        .param("sortOrder", "5")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"))
                .andExpect(flash().attributeExists("message"));

        // The LOADED row is saved, not the bound form object: that is what keeps
        // the id from the URL and the stored created_at intact.
        Mockito.verify(attendanceStatusService).save(same(existing));
        assertThat(existing.getId()).isEqualTo(1L);
        assertThat(existing.getCode()).isEqualTo("present_active");
        assertThat(existing.getLabel()).isEqualTo("Present (in class)");
        assertThat(existing.getSortOrder()).isEqualTo(5);
        assertThat(existing.isIsExcused()).isFalse();
        assertThat(existing.isIsActive()).isTrue();
    }

    @Test void updateCannotRetargetAnotherRow() throws Exception {
        // A posted id is ignored -- @InitBinder denies it and update copies onto
        // the row loaded from the path variable.
        mvc.perform(post("/superadmin/attendance-statuses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "2")
                        .param("code", "present")
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceStatus.class);
        Mockito.verify(attendanceStatusService).save(captor.capture());
        assertThat(captor.getValue().getId())
                .as("the row changed is the one in the URL, never a posted id")
                .isEqualTo(1L);
        Mockito.verify(attendanceStatusService, Mockito.never()).findById(2L);
    }

    @Test void updateRejectsInvalidInputAndNeverSaves() throws Exception {
        mvc.perform(post("/superadmin/attendance-statuses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses/1/edit"))
                .andExpect(flash().attribute("error", "Code is required."));
        Mockito.verify(attendanceStatusService, Mockito.never()).save(any());
    }

    @Test void updateOfAMissingRowRedirectsToTheList() throws Exception {
        Mockito.when(attendanceStatusService.findById(99L)).thenReturn(Optional.empty());
        mvc.perform(post("/superadmin/attendance-statuses/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "present")
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"))
                .andExpect(flash().attributeExists("error"));
        Mockito.verify(attendanceStatusService, Mockito.never()).save(any());
    }

    @Test void updateTranslatesADatabaseRejectionIntoAFlashError() throws Exception {
        Mockito.when(attendanceStatusService.save(any()))
                .thenThrow(new DataIntegrityViolationException("chk_ssts_attendance_statuses_sort_order"));
        mvc.perform(post("/superadmin/attendance-statuses/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "present")
                        .param("label", "Present"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses/1/edit"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/attendance-statuses/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"))
                .andExpect(flash().attributeExists("message"));
        Mockito.verify(attendanceStatusService).deleteById(1L);
    }

    @Test void deleteOfAMissingRowReportsAnError() throws Exception {
        Mockito.when(attendanceStatusService.deleteById(99L)).thenReturn(false);
        mvc.perform(post("/superadmin/attendance-statuses/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test void deleteRefusedByAttendanceEntriesBecomesAFlashErrorNotA500() throws Exception {
        Mockito.when(attendanceStatusService.deleteById(1L))
                .thenThrow(new DataIntegrityViolationException("fk_ssts_attendance_entries_status"));
        mvc.perform(post("/superadmin/attendance-statuses/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-statuses"))
                .andExpect(flash().attribute("error", containsString("Deactivate it instead of deleting it")));
    }

    private static SstsAttendanceStatus attendanceStatus(long id, String code, String label, int sortOrder,
                                                boolean excused, boolean active) {
        SstsAttendanceStatus s = new SstsAttendanceStatus();
        s.setId(id);
        s.setCode(code);
        s.setLabel(label);
        s.setSortOrder(sortOrder);
        s.setIsExcused(excused);
        s.setIsActive(active);
        return s;
    }
}