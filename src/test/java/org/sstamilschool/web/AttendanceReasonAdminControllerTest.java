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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import org.sstamilschool.controller.AttendanceReasonAdminController;
import org.sstamilschool.model.SstsAttendanceReason;
import org.sstamilschool.service.AttendanceReasonService;
import org.sstamilschool.service.FeatureFlagService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Mirrors RoleAdminControllerTest for the /superadmin/attendance-reasons module.
 * TestSecurityConfig permitAll's every URL, so the real SecurityConfig filter
 * chain is not exercised here -- @PreAuthorize on the controller still denies
 * anonymous and non-super-admin users.
 *
 * <p>The mass-assignment deny-list is the interesting one: the update path writes
 * onto the LOADED row, so a crafted id/createdAt on the POST cannot retarget the
 * save or rewrite the creation stamp. That is pinned below by disagreeing
 * deliberately with what the client posted.
 */
@WebMvcTest(AttendanceReasonAdminController.class)
@Import(TestSecurityConfig.class)
class AttendanceReasonAdminControllerTest {

    @Autowired MockMvc mvc;

    // Loaded because CommonModelAdvice (a @ControllerAdvice) is in every slice.
    @MockitoBean FeatureFlagService featureFlagService;

    @MockitoBean AttendanceReasonService attendanceReasonService;

    @BeforeEach
    void setup() {
        FeatureFlagTestSupport.allReleased(featureFlagService);
        // The slice context is shared across test methods, so the invocation
        // counts several of these assert on would otherwise leak between them.
        Mockito.clearInvocations(attendanceReasonService);

        SstsAttendanceReason illness = new SstsAttendanceReason();
        illness.setId(1L);
        illness.setCode("illness");
        illness.setLabel("Illness");
        illness.setIsActive(true);

        Mockito.when(attendanceReasonService.findAll()).thenReturn(List.of(illness));
        Mockito.when(attendanceReasonService.findById(1L)).thenReturn(Optional.of(illness));
        Mockito.when(attendanceReasonService.save(any())).thenAnswer(inv -> inv.getArgument(0));
        Mockito.when(attendanceReasonService.deleteById(1L)).thenReturn(true);
    }

    @Test void listRequiresAuthentication() throws Exception {
        mvc.perform(get("/superadmin/attendance-reasons"))
                .andExpect(status().isForbidden());
    }

    @Test void nonSuperAdminGetsForbidden() throws Exception {
        mvc.perform(get("/superadmin/attendance-reasons").with(user("parent1").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test void listRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-reasons").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-reasons/list"))
                // @WebMvcTest renders the real template, so these prove the joined
                // reason and the shared delete-confirm script reached the response.
                .andExpect(content().string(containsString("illness")))
                .andExpect(content().string(containsString("Illness")))
                .andExpect(content().string(containsString("Attendance Reasons")))
                .andExpect(content().string(containsString("/js/inline-delete.js")));
    }

    @Test void emptyListRendersTheEmptyState() throws Exception {
        Mockito.when(attendanceReasonService.findAll()).thenReturn(List.of());

        mvc.perform(get("/superadmin/attendance-reasons").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No attendance reasons yet")));
    }

    @Test void newFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-reasons/new").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-reasons/form"))
                .andExpect(content().string(containsString("New attendance reason")))
                .andExpect(content().string(containsString("name=\"code\"")))
                .andExpect(content().string(containsString("name=\"label\"")))
                .andExpect(content().string(containsString("name=\"isActive\"")));
    }

    @Test void editFormRendersForSuperAdmin() throws Exception {
        mvc.perform(get("/superadmin/attendance-reasons/1/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("superadmin/attendance-reasons/form"))
                .andExpect(content().string(containsString("Edit attendance reason")));
    }

    @Test void editOfAMissingRowRedirectsToTheList() throws Exception {
        Mockito.when(attendanceReasonService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/superadmin/attendance-reasons/99/edit").with(user("ssts_admin").roles("SUPER_ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons"));
    }

    @Test void createWithValidDataRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/attendance-reasons")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "family_emergency")
                        .param("label", "Family Emergency")
                        .param("isActive", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceReason.class);
        Mockito.verify(attendanceReasonService).save(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("family_emergency");
        assertThat(captor.getValue().getLabel()).isEqualTo("Family Emergency");
        assertThat(captor.getValue().isIsActive()).isTrue();
        assertThat(captor.getValue().getId())
                .as("id is server-managed, never taken from the POST")
                .isNull();
    }

    @Test void createStoresInActiveWhenTheCheckboxIsUnticked() throws Exception {
        // The entity field defaults to true, so an absent checkbox must NOT be
        // left to the binder default or "deactivate on create" is impossible.
        mvc.perform(post("/superadmin/attendance-reasons")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "legacy")
                        .param("label", "Legacy"))
                .andExpect(status().is3xxRedirection());

        var captor = ArgumentCaptor.forClass(SstsAttendanceReason.class);
        Mockito.verify(attendanceReasonService).save(captor.capture());
        assertThat(captor.getValue().isIsActive()).isFalse();
    }

    @Test void createRejectsABlankCodeWithoutCallingTheService() throws Exception {
        mvc.perform(post("/superadmin/attendance-reasons")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "   ")
                        .param("label", "Family Emergency"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons/new"));

        Mockito.verify(attendanceReasonService, Mockito.never()).save(any());
    }

    @Test void createRejectsACodeLongerThanTheColumn() throws Exception {
        // maxlength is client-side only, so the controller re-checks the limit.
        mvc.perform(post("/superadmin/attendance-reasons")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "a".repeat(51))
                        .param("label", "Too long"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons/new"));

        Mockito.verify(attendanceReasonService, Mockito.never()).save(any());
    }

    @Test void createTranslatesADuplicateCodeIntoAFlashError() throws Exception {
        Mockito.when(attendanceReasonService.save(any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uq_ssts_attendance_reasons_code"));

        mvc.perform(post("/superadmin/attendance-reasons")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "illness")
                        .param("label", "Illness"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons/new"));
    }

    @Test void updateWritesOntoTheStoredRowNotThePostedOne() throws Exception {
        mvc.perform(post("/superadmin/attendance-reasons/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("id", "999")
                        .param("code", "ill")
                        .param("label", "Illness (updated)"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons"));

        var captor = ArgumentCaptor.forClass(SstsAttendanceReason.class);
        Mockito.verify(attendanceReasonService).save(captor.capture());
        SstsAttendanceReason saved = captor.getValue();
        assertThat(saved.getId())
                .as("the URL id wins; a posted id cannot retarget the save")
                .isEqualTo(1L);
        assertThat(saved.getCode()).isEqualTo("ill");
        assertThat(saved.getLabel()).isEqualTo("Illness (updated)");
        assertThat(saved.isIsActive())
                .as("an unchecked checkbox is absent from the POST, which means off")
                .isFalse();
    }

    @Test void updateOfAMissingRowRedirectsToTheListWithAnError() throws Exception {
        Mockito.when(attendanceReasonService.findById(99L)).thenReturn(Optional.empty());

        mvc.perform(post("/superadmin/attendance-reasons/99")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "illness")
                        .param("label", "Illness"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons"));

        Mockito.verify(attendanceReasonService, Mockito.never()).save(any());
    }

    @Test void updateRejectsABlankLabelAndSavesNothing() throws Exception {
        mvc.perform(post("/superadmin/attendance-reasons/1")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf())
                        .param("code", "illness")
                        .param("label", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons/1/edit"));

        Mockito.verify(attendanceReasonService, Mockito.never()).save(any());
    }

    @Test void deleteRedirectsToList() throws Exception {
        mvc.perform(post("/superadmin/attendance-reasons/1/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons"));

        Mockito.verify(attendanceReasonService).deleteById(1L);
    }

    @Test void deleteOfAMissingRowStillRedirectsToList() throws Exception {
        Mockito.when(attendanceReasonService.deleteById(99L)).thenReturn(false);

        mvc.perform(post("/superadmin/attendance-reasons/99/delete")
                        .with(user("ssts_admin").roles("SUPER_ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/attendance-reasons"));
    }
}